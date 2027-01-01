package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.ProjectServiceAssignment;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceListResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectAssignmentService {

    private static final String SERVICE_RESOURCE = "Service";
    private static final String SERVICE_ID = "serviceId";

    private final ProjectServiceAssignmentRepository assignments;
    private final ManagedServiceRepository services;
    private final ServiceUsageService usage;
    private final ActorNameService actorNames;
    private final ProjectLockService projectLocks;
    private final AccessService access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ProjectServiceListResponse list(long projectId, Caller caller) {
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
                .map(row -> ProjectMapper.toResponse(row, Lookup.require(servicesById, row.getServiceId()), names))
                .sorted(Comparator.comparing(ProjectServiceResponse::name))
                .toList());
    }

    public void assign(long projectId, long serviceId, Caller caller) {
        projectLocks.lockForChange(projectId, caller);
        access.requireServiceAssignment(caller);
        if (!services.existsById(serviceId)) {
            throw new ResourceNotFoundException(SERVICE_RESOURCE);
        }
        if (!assignments.existsById(new ProjectServiceAssignment.Key(projectId, serviceId))) {
            assignments.save(new ProjectServiceAssignment(projectId, serviceId));
            audit.record(AuditAction.PROJECT_SERVICE_ADDED, projectId, SERVICE_ID, null, serviceId);
            log.info("User {} assigned service {} to project {}", caller.userId(), serviceId, projectId);
        }
    }

    public void remove(long projectId, long serviceId, boolean evenIfDelivered, Caller caller) {
        projectLocks.lockForChange(projectId, caller);
        access.requireServiceAssignment(caller);
        ProjectServiceAssignment assignment = assignments
                .findById(new ProjectServiceAssignment.Key(projectId, serviceId))
                .orElseThrow(() -> new ResourceNotFoundException(SERVICE_RESOURCE));
        usage.requireUnused(serviceId, projectId, evenIfDelivered);
        assignments.delete(assignment);
        audit.record(AuditAction.PROJECT_SERVICE_REMOVED, projectId, SERVICE_ID, serviceId, null);
        log.info("User {} removed service {} from project {}", caller.userId(), serviceId, projectId);
    }
}
