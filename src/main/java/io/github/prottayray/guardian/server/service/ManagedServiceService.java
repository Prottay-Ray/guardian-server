package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.mapper.ManagedServiceMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.CreateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateServiceRequest;
import io.github.prottayray.guardian.server.responsedto.AgentServiceResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ManagedServiceService {

    private static final String RESOURCE = "Service";
    private static final long DEFAULT_GRACE_PERIOD_MS = Duration.ofDays(1).toMillis();

    private final ManagedServiceRepository services;
    private final ServiceUsageService usage;
    private final AccessService access;
    private final ServiceAccessService serviceAccess;
    private final AuditService audit;

    public CursorPageResponse<ManagedServiceResponse> list(
            @Nullable Long projectId, CursorPageRequest page, Caller caller) {
        if (projectId != null) {
            access.requireServicesOfProject(projectId, caller);
        }
        Optional<Set<Long>> projectIds =
                projectId == null ? serviceAccess.findProjects(caller) : Optional.of(Set.of(projectId));
        List<ManagedService> rows = services.findPage(
                projectIds.isEmpty(), projectIds.orElse(Set.of()), page.idAfterCursor(), page.fetchLimit());
        log.debug("Listed {} services", rows.size());
        return CursorPageResponse.of(rows, page, ManagedService::getId, ManagedServiceMapper::toResponse);
    }

    // Also for a person who only has a flow of the project.
    public List<AgentServiceResponse> listForAgent(long projectId, Caller caller) {
        access.requireServicesOfProject(projectId, caller);
        List<ManagedService> rows = services.findByProject(projectId);
        log.debug("Listed {} services of project {} for an agent", rows.size(), projectId);
        return rows.stream().map(ManagedServiceMapper::toAgentResponse).toList();
    }

    public ManagedServiceResponse get(long id, Caller caller) {
        serviceAccess.requireVisible(id, caller);
        return services.findById(id)
                .map(ManagedServiceMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
    }

    @Transactional
    public ManagedServiceResponse create(CreateServiceRequest request) {
        if (services.existsByName(request.name())) {
            throw new ApiException(ErrorCode.CONFLICT, "The service name is already in use");
        }
        long gracePeriodMs =
                Objects.requireNonNullElse(request.credentialRotationGracePeriodMs(), DEFAULT_GRACE_PERIOD_MS);
        ManagedService service =
                services.save(new ManagedService(request.name(), request.description(), gracePeriodMs));
        audit.recordChange(AuditAction.SERVICE_CREATED, service.getId(), Map.of(), AuditMapper.describe(service));
        log.info("Created service {}", service.getId());
        return ManagedServiceMapper.toResponse(service);
    }

    @Transactional
    public ManagedServiceResponse update(long id, UpdateServiceRequest request) {
        ManagedService service =
                services.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        if (request.status() == EntityStatus.INACTIVE) {
            usage.requireUnused(id, null, Boolean.TRUE.equals(request.evenIfDelivered()));
        }
        Map<String, String> before = AuditMapper.describe(service);
        Optional.ofNullable(request.description()).ifPresent(service::describe);
        Optional.ofNullable(request.credentialRotationGracePeriodMs()).ifPresent(service::changeRotationGracePeriod);
        Optional.ofNullable(request.status()).ifPresent(service::changeStatus);
        audit.recordChange(AuditAction.SERVICE_UPDATED, id, before, AuditMapper.describe(service));
        log.info("Updated service {}: status {}", id, service.getStatus());
        return ManagedServiceMapper.toResponse(services.saveAndFlush(service));
    }
}
