package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.ManagedServiceMapper;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.CreateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateServiceRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
@Transactional(readOnly = true)
public class ManagedServiceService {

    private static final String RESOURCE = "Service";
    private static final long DEFAULT_GRACE_PERIOD_MS = Duration.ofDays(1).toMillis();

    private final ManagedServiceRepository services;
    private final FlowRepository flows;

    public CursorPageResponse<ManagedServiceResponse> list(CursorPageRequest page) {
        List<ManagedService> rows = services.findByIdGreaterThanOrderByIdAsc(page.idAfterCursor(), page.fetchLimit());
        log.debug("Listed {} services", rows.size());
        return CursorPageResponse.of(rows, page, ManagedService::getId, ManagedServiceMapper::toResponse);
    }

    public ManagedServiceResponse get(long id) {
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
        log.info("Created service {}", service.getId());
        return ManagedServiceMapper.toResponse(service);
    }

    @Transactional
    public ManagedServiceResponse update(long id, UpdateServiceRequest request) {
        ManagedService service =
                services.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE));
        if (request.status() == EntityStatus.INACTIVE) {
            requireUnused(id);
        }
        Optional.ofNullable(request.description()).ifPresent(service::describe);
        Optional.ofNullable(request.credentialRotationGracePeriodMs()).ifPresent(service::changeRotationGracePeriod);
        Optional.ofNullable(request.status()).ifPresent(service::changeStatus);
        log.info("Updated service {}: status {}", id, service.getStatus());
        return ManagedServiceMapper.toResponse(services.saveAndFlush(service));
    }

    private void requireUnused(long id) {
        Page<FlowReference> users = flows.findByServiceInPublishedVersion(
                id, EntityStatus.ACTIVE, PageRequest.ofSize(Limits.FLOWS_PER_ERROR));
        if (!users.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_IN_USE,
                    "An active flow's published version uses this service",
                    Map.of("flows", users.getContent(), "flowCount", users.getTotalElements()));
        }
    }
}
