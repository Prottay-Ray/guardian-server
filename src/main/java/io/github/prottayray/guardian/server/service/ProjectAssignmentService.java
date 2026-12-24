package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ProjectServiceAssignment;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceListResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
public class ProjectAssignmentService {

    private static final String SERVICE_RESOURCE = "Service";

    private final ProjectServiceAssignmentRepository assignments;
    private final ManagedServiceRepository services;
    private final FlowRepository flows;
    private final ActorNameService actorNames;
    private final ProjectLockService projectLocks;
    private final AccessService access;

    @Transactional(readOnly = true)
    public ProjectServiceListResponse list(long projectId, SessionIdentity caller) {
        access.requireProject(projectId, AccessLevel.VIEWER, caller);
        List<ProjectServiceAssignment> rows = assignments.findByProjectId(projectId);
        Map<Long, ManagedService> servicesById =
                services
                        .findAllById(rows.stream()
                                .map(ProjectServiceAssignment::getServiceId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(ManagedService::getId, Function.identity()));
        ActorNames names = actorNames.find(rows, row -> Stream.of(row.getCreatedBy()));
        return new ProjectServiceListResponse(rows.stream()
                .map(row -> ProjectMapper.toResponse(row, servicesById.get(row.getServiceId()), names))
                .sorted(Comparator.comparing(ProjectServiceResponse::name))
                .toList());
    }

    public void assign(long projectId, long serviceId, SessionIdentity caller) {
        projectLocks.lockForChange(projectId, caller);
        if (!services.existsById(serviceId)) {
            throw new ResourceNotFoundException(SERVICE_RESOURCE);
        }
        if (!assignments.existsById(new ProjectServiceAssignment.Key(projectId, serviceId))) {
            assignments.save(new ProjectServiceAssignment(projectId, serviceId));
            log.info("User {} assigned service {} to project {}", caller.userId(), serviceId, projectId);
        }
    }

    public void remove(long projectId, long serviceId, SessionIdentity caller) {
        projectLocks.lockForChange(projectId, caller);
        ProjectServiceAssignment assignment = assignments
                .findById(new ProjectServiceAssignment.Key(projectId, serviceId))
                .orElseThrow(() -> new ResourceNotFoundException(SERVICE_RESOURCE));
        requireUnused(projectId, serviceId);
        assignments.delete(assignment);
        log.info("User {} removed service {} from project {}", caller.userId(), serviceId, projectId);
    }

    private void requireUnused(long projectId, long serviceId) {
        Page<FlowReference> users =
                flows.findPublishedWithService(serviceId, projectId, PageRequest.ofSize(Limits.FLOWS_PER_ERROR));
        if (!users.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_IN_USE,
                    "A flow of the project that is switched on uses this service",
                    Map.of("flows", users.getContent(), "flowCount", users.getTotalElements()));
        }
    }
}
