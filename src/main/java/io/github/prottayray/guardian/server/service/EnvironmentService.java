package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.mapper.EnvironmentMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ServiceCredentialRepository;
import io.github.prottayray.guardian.server.requestdto.CreateEnvironmentRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateEnvironmentRequest;
import io.github.prottayray.guardian.server.responsedto.AudienceListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class EnvironmentService {

    private static final String RESOURCE = "Environment";

    private final EnvironmentRepository environments;
    private final ServiceCredentialRepository credentials;
    private final FlowPublicationRepository publications;
    private final FlowRepository flows;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public EnvironmentListResponse list() {
        List<Environment> rows = environments.findAllByOrderByTypeAscIdAsc();
        log.debug("Listed {} environments", rows.size());
        return new EnvironmentListResponse(
                rows.stream().map(EnvironmentMapper::toResponse).toList());
    }

    @Transactional(readOnly = true)
    public EnvironmentResponse get(long id) {
        return environments
                .findById(id)
                .map(EnvironmentMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
    }

    @Transactional(readOnly = true)
    public AudienceListResponse listAudiences(long id, Caller caller) {
        if (!environments.existsById(id)) {
            throw new ResourceNotFoundException(RESOURCE);
        }
        return new AudienceListResponse(publications.findAudienceIds(
                id,
                caller.userId(),
                caller.admin(),
                caller.limitedToProjects().map(ids -> ids.toArray(Long[]::new)).orElse(null),
                Limits.AUDIENCE_SUGGESTIONS));
    }

    public EnvironmentResponse create(CreateEnvironmentRequest request) {
        requireNameAvailable(request.name());
        Environment environment = environments.save(
                Environment.staging(request.name(), request.description(), Boolean.TRUE.equals(request.isProtected())));
        audit.recordChange(
                AuditAction.ENVIRONMENT_CREATED, environment.getId(), Map.of(), AuditMapper.describe(environment));
        log.info("Created environment {}", environment.getId());
        return EnvironmentMapper.toResponse(environment);
    }

    public EnvironmentResponse update(long id, UpdateEnvironmentRequest request) {
        Environment environment = lock(id);
        if (request.name() != null || request.status() != null || request.isProtected() != null) {
            requireAdjustable(environment);
        }
        if (request.name() != null && !request.name().equalsIgnoreCase(environment.getName())) {
            requireNameAvailable(request.name());
        }
        requirePossible(id, request);
        Map<String, String> before = AuditMapper.describe(environment);
        Optional.ofNullable(request.name()).ifPresent(environment::rename);
        Optional.ofNullable(request.description()).ifPresent(environment::describe);
        Optional.ofNullable(request.status()).ifPresent(environment::changeStatus);
        Optional.ofNullable(request.isProtected()).ifPresent(environment::protect);
        audit.recordChange(AuditAction.ENVIRONMENT_UPDATED, id, before, AuditMapper.describe(environment));
        log.info("Updated environment {}: status {}", id, environment.getStatus());
        return EnvironmentMapper.toResponse(environments.saveAndFlush(environment));
    }

    public void delete(long id) {
        Environment environment = lock(id);
        requireAdjustable(environment);
        if (credentials.existsByEnvironmentId(id) || publications.existsByEnvironmentId(id)) {
            throw new ApiException(
                    ErrorCode.ENVIRONMENT_IN_USE, "The environment was already used, so it can only be switched off");
        }
        environments.delete(environment);
        audit.recordChange(AuditAction.ENVIRONMENT_DELETED, id, AuditMapper.describe(environment), Map.of());
        log.info("Deleted environment {}", id);
    }

    private Environment lock(long id) {
        return environments.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
    }

    private void requirePossible(long id, UpdateEnvironmentRequest request) {
        PageRequest some = PageRequest.ofSize(Limits.FLOWS_PER_ERROR);
        if (request.status() == EntityStatus.INACTIVE) {
            requireNone(flows.findPublishedInEnvironment(id, some), "Switch off every flow in this environment first");
        }
        // Everybody with an audience would suddenly get the setting of the whole environment.
        if (Boolean.TRUE.equals(request.isProtected())) {
            requireNone(
                    flows.findWithAudiences(id, some),
                    "A protected environment cannot be split into audiences. Remove the settings for audiences first");
        }
    }

    private static void requireNone(Page<FlowReference> found, String message) {
        if (!found.isEmpty()) {
            throw new ApiException(
                    ErrorCode.ENVIRONMENT_IN_USE,
                    message,
                    Map.of("flows", found.getContent(), "flowCount", found.getTotalElements()));
        }
    }

    private void requireNameAvailable(String name) {
        if (environments.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "The environment name is already in use");
        }
    }

    private static void requireAdjustable(Environment environment) {
        if (environment.isFixed()) {
            throw new ApiException(
                    ErrorCode.ENVIRONMENT_FIXED, "Only the description of this environment can be changed");
        }
    }
}
