package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import io.github.prottayray.guardian.server.responsedto.ServiceProjectResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceUsageResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Says who uses a service. A flow can block requests of its services, so everybody who works with a service finds out
 * which projects do that, also when they cannot see the flows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceOverviewService {
    private final ServiceAccessService serviceAccess;
    private final AccessLevelService levels;
    private final ProjectRepository projects;
    private final ProjectServiceAssignmentRepository assignments;
    private final FlowRepository flows;
    private final VersionDeliveryRepository deliveries;

    public ServiceUsageResponse findUsage(long serviceId, Caller caller) {
        serviceAccess.requireVisible(serviceId, caller);
        Set<Long> assigned = assignments.findProjectIds(serviceId);
        Map<Long, List<Flow>> flowsByProject = flows.findAllById(deliveries.findFlowIdsWithService(serviceId)).stream()
                .collect(Collectors.groupingBy(Flow::getProjectId));
        Set<Long> projectIds = new TreeSet<>(assigned);
        projectIds.addAll(flowsByProject.keySet());
        Set<Long> visible = levels.onProjects(projectIds, caller).keySet();
        List<ServiceProjectResponse> users = projects.findAllByIdInOrderByNameAscIdAsc(projectIds).stream()
                .map(project -> describe(
                        project,
                        assigned.contains(project.getId()),
                        visible.contains(project.getId()),
                        flowsByProject.getOrDefault(project.getId(), List.of()),
                        caller))
                .toList();
        log.debug("Service {} is used by {} projects", serviceId, users.size());
        return new ServiceUsageResponse(users);
    }

    private ServiceProjectResponse describe(
            Project project, boolean isAssigned, boolean isVisible, List<Flow> users, Caller caller) {
        Set<Long> visibleIds = levels.onFlows(users, caller).keySet();
        List<FlowReference> visibleFlows = users.stream()
                .filter(flow -> visibleIds.contains(flow.getId()))
                .map(flow -> new FlowReference(flow.getId(), flow.getName()))
                .toList();
        return new ServiceProjectResponse(
                project.getId(),
                project.getName(),
                isAssigned,
                isVisible,
                visibleFlows,
                visibleFlows.size() < users.size());
    }
}
