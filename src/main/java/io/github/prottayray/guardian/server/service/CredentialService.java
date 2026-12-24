package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.CredentialStatus;
import io.github.prottayray.guardian.server.enums.CredentialType;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.CredentialMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.model.StoredSecret;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.CredentialResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.IssuedCredentialResponse;
import io.github.prottayray.guardian.server.util.Base64Url;
import io.github.prottayray.guardian.server.util.SecureRandomBytes;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CredentialService {

    private static final int SECRET_BYTES = 32;
    private static final String SERVICE_RESOURCE = "Service";

    private final ManagedServiceRepository services;
    private final EnvironmentRepository environments;
    private final ServiceCredentialRepository credentials;
    private final ActorNameService actorNames;
    private final SecretStore secretStore;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CursorPageResponse<CredentialResponse> list(
            long serviceId, @Nullable Long environmentId, CursorPageRequest page) {
        if (!services.existsById(serviceId)) {
            throw new ResourceNotFoundException(SERVICE_RESOURCE);
        }
        List<ServiceCredential> rows =
                credentials.findPage(serviceId, environmentId, page.idBeforeCursor(), page.fetchLimit());
        log.debug("Listed {} credentials of service {}", rows.size(), serviceId);
        ActorNames names = findActorNames(rows);
        return CursorPageResponse.of(
                rows, page, ServiceCredential::getId, credential -> CredentialMapper.toResponse(credential, names));
    }

    public IssuedCredentialResponse generate(long serviceId, long environmentId) {
        ManagedService service = lockActiveService(serviceId);
        requireActiveEnvironment(environmentId);
        if (findActive(serviceId, environmentId).isPresent()) {
            throw new ApiException(
                    ErrorCode.CONFLICT, "This environment already has an active credential, rotate it instead");
        }
        return issue(service, environmentId, clock.instant());
    }

    public IssuedCredentialResponse rotate(long serviceId, long environmentId, long actorId) {
        ManagedService service = lockActiveService(serviceId);
        requireActiveEnvironment(environmentId);
        ServiceCredential current = findActive(serviceId, environmentId)
                .orElseThrow(() -> new ApiException(ErrorCode.CONFLICT, "There is no active credential to rotate"));
        Instant now = clock.instant();
        long gracePeriodMs = service.getCredentialRotationGracePeriodMs();
        if (gracePeriodMs == 0) {
            current.revoke(actorId, now);
        } else {
            current.retire(now.plusMillis(gracePeriodMs));
        }
        // Hibernate runs inserts before updates, which would briefly break the one-active-credential index.
        credentials.saveAndFlush(current);
        log.info("User {} rotated credential {} of service {}", actorId, current.getId(), serviceId);
        return issue(service, environmentId, now);
    }

    public CredentialResponse revoke(long serviceId, long credentialId, long actorId) {
        services.findByIdForUpdate(serviceId).orElseThrow(() -> new ResourceNotFoundException(SERVICE_RESOURCE));
        ServiceCredential credential = credentials
                .findByIdAndServiceId(credentialId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Credential"));
        if (!credential.isRevoked()) {
            credential.revoke(actorId, clock.instant());
            log.info("User {} revoked credential {} of service {}", actorId, credentialId, serviceId);
        }
        return CredentialMapper.toResponse(credential, findActorNames(List.of(credential)));
    }

    private ActorNames findActorNames(List<ServiceCredential> rows) {
        return actorNames.find(rows, row -> Stream.of(row.getCreatedBy(), row.getRevokedBy()));
    }

    private ManagedService lockActiveService(long serviceId) {
        ManagedService service = services.findByIdForUpdate(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException(SERVICE_RESOURCE));
        if (!service.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "The service is inactive");
        }
        return service;
    }

    private void requireActiveEnvironment(long environmentId) {
        boolean active = environments
                .findByIdForShare(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment"))
                .isActive();
        if (!active) {
            throw new ApiException(ErrorCode.CONFLICT, "The environment is inactive");
        }
    }

    private Optional<ServiceCredential> findActive(long serviceId, long environmentId) {
        return credentials.findByServiceIdAndEnvironmentIdAndTypeAndStatus(
                serviceId, environmentId, CredentialType.HMAC, CredentialStatus.ACTIVE);
    }

    private IssuedCredentialResponse issue(ManagedService service, long environmentId, Instant now) {
        byte[] secret = SecureRandomBytes.generate(SECRET_BYTES);
        StoredSecret stored = secretStore.store(service.getId(), secret);
        ServiceCredential credential =
                credentials.save(ServiceCredential.hmac(service.getId(), environmentId, stored, now));
        log.info(
                "Issued credential {} for service {} in environment {}",
                credential.getId(),
                service.getId(),
                environmentId);
        return new IssuedCredentialResponse(
                credential.getId(), environmentId, service.getName(), Base64Url.encode(secret));
    }
}
