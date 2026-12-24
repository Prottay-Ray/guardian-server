package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ServiceCredential;
import io.github.prottayray.guardian.server.enums.CredentialType;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.exception.SdkAuthenticationException;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.SignedRequest;
import io.github.prottayray.guardian.server.properties.SdkProperties;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.NonceRepository;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SdkAuthenticationService {

    private final ManagedServiceRepository services;
    private final EnvironmentRepository environments;
    private final ServiceCredentialRepository credentials;
    private final NonceRepository nonces;
    private final SecretStore secretStore;
    private final SdkProperties properties;
    private final Clock clock;

    public SdkIdentity authenticate(SignedRequest request, String signature) {
        requireFresh(request.timestamp());
        ManagedService service = services.findByName(request.serviceName())
                .filter(ManagedService::isActive)
                .orElseThrow(() -> new SdkAuthenticationException("unknown or inactive service"));
        ServiceCredential credential = credentials
                .findByIdAndServiceId(parseNumber(request.credentialId()), service.getId())
                .filter(candidate -> candidate.getType() == CredentialType.HMAC)
                .filter(candidate -> candidate.isUsableAt(clock.instant()))
                .filter(candidate ->
                        environments.existsByIdAndStatus(candidate.getEnvironmentId(), EntityStatus.ACTIVE))
                .orElseThrow(() -> new SdkAuthenticationException(
                        "unknown, expired or revoked credential, or inactive environment"));
        requireSignature(request.sign(secretStore.retrieve(credential)), signature);
        reserveNonce(credential.getId(), request.nonce());
        log.debug("Authenticated service {} with credential {}", service.getId(), credential.getId());
        return new SdkIdentity(
                service.getId(),
                service.getName(),
                credential.getEnvironmentId(),
                credential.getId(),
                request.instanceId(),
                request.audienceId());
    }

    private void requireFresh(String timestamp) {
        long difference = Math.abs(clock.millis() - parseNumber(timestamp));
        if (difference > properties.timestampSkew().toMillis()) {
            throw new SdkAuthenticationException("timestamp outside the accepted window");
        }
    }

    private static void requireSignature(String expected, String actual) {
        if (!MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            throw new SdkAuthenticationException("signature mismatch");
        }
    }

    private void reserveNonce(long credentialId, String nonce) {
        // A timestamp can be one skew ahead and stay valid until one skew behind, hence twice the skew.
        Duration ttl = properties.timestampSkew().multipliedBy(2).plusSeconds(1);
        if (!nonces.reserve(credentialId, nonce, ttl)) {
            throw new SdkAuthenticationException("nonce reuse");
        }
    }

    private static long parseNumber(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new SdkAuthenticationException("malformed number", exception);
        }
    }
}
