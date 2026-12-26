package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ProjectManager;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import io.github.prottayray.guardian.server.responsedto.ServiceFlowResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceFlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceProjectResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceUsageResponse;
import java.util.Comparator;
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
 * which flows do that and whom to ask, also when they cannot open these flows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceOverviewService {

    private static final int MANAGERS = 3;

    private final ServiceAccessService serviceAccess;
    private final AccessLevelService levels;
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final ProjectServiceAssignmentRepository assignments;
    private final FlowRepository flows;
    private final FlowSettingRepository settings;
    private final VersionDeliveryRepository deliveries;

    public ServiceUsageResponse findUsage(long serviceId, Caller caller) {
        serviceAccess.requireVisible(serviceId, caller);
        Set<Long> assigned = assignments.findProjectIds(serviceId);
        Map<Long, List<ServiceFlowResponse>> flowsByProject = findFlows(serviceId, caller);
        Set<Long> projectIds = new TreeSet<>(assigned);
        projectIds.addAll(flowsByProject.keySet());
        Set<Long> visible = levels.onProjects(projectIds, caller).keySet();
        List<ServiceProjectResponse> users = projects.findAllByIdInOrderByNameAscIdAsc(projectIds).stream()
                .map(project -> new ServiceProjectResponse(
                        project.getId(),
                        project.getName(),
                        assigned.contains(project.getId()),
                        visible.contains(project.getId()),
                        flowsByProject.getOrDefault(project.getId(), List.of())))
                .toList();
        log.debug("Service {} is used by {} projects", serviceId, users.size());
        return new ServiceUsageResponse(users);
    }

    // By the ID of their project.
    private Map<Long, List<ServiceFlowResponse>> findFlows(long serviceId, Caller caller) {
        Map<Long, List<FlowSetting>> settingsByFlow =
                settings
                        .findByIdInOrderByEnvironmentIdAscIdAsc(deliveries.findSettingIdsWithService(serviceId))
                        .stream()
                        .collect(Collectors.groupingBy(FlowSetting::getFlowId));
        List<Flow> users = flows.findAllById(settingsByFlow.keySet()).stream()
                .sorted(Comparator.comparing(Flow::getName).thenComparing(Flow::getId))
                .toList();
        Set<Long> visibleIds = levels.onFlows(users, caller).keySet();
        Map<Long, List<String>> managers = findManagers(users.stream()
                .filter(flow -> !visibleIds.contains(flow.getId()))
                .map(Flow::getProjectId)
                .collect(Collectors.toSet()));
        return users.stream()
                .collect(Collectors.groupingBy(
                        Flow::getProjectId,
                        Collectors.mapping(
                                flow -> toResponse(
                                        flow,
                                        visibleIds.contains(flow.getId()),
                                        settingsByFlow.get(flow.getId()),
                                        managers.getOrDefault(flow.getProjectId(), List.of())),
                                Collectors.toList())));
    }

    // Some people have their email address as their name, which is nobody else's business.
    private Map<Long, List<String>> findManagers(Set<Long> projectIds) {
        return members.findActiveManagers(projectIds).stream()
                .filter(manager -> !manager.displayName().contains("@"))
                .collect(Collectors.groupingBy(
                        ProjectManager::projectId,
                        Collectors.mapping(
                                ProjectManager::displayName,
                                Collectors.collectingAndThen(
                                        Collectors.toList(),
                                        names -> names.stream().limit(MANAGERS).toList()))));
    }

    private static ServiceFlowResponse toResponse(
            Flow flow, boolean isVisible, List<FlowSetting> settings, List<String> managers) {
        return new ServiceFlowResponse(
                flow.getId(),
                flow.getName(),
                isVisible,
                settings.stream()
                        .map(setting -> new ServiceFlowSettingResponse(
                                setting.getEnvironmentId(),
                                setting.getState().audienceIds(),
                                setting.getEnforcementMode()))
                        .toList(),
                isVisible ? List.of() : managers);
    }
}
