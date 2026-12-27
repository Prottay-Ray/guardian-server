package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.OtherFlow;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Describes flows to somebody who sees one of their services, but may not be able to open them.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OtherFlowService {

    private final FlowRepository flows;
    private final ProjectRepository projects;
    private final AccessLevelService levels;
    private final ProjectManagerService managers;

    // By their ID. Without the flows that the token of an agent does not cover, because it must not name them.
    public Map<Long, OtherFlow> describe(Set<Long> flowIds, Caller caller) {
        List<Flow> found = flows.findAllById(flowIds).stream()
                .filter(flow -> caller.coversFlow(flow.getId(), flow.getProjectId()))
                .toList();
        Set<Long> visibleIds = levels.onFlows(found, caller).keySet();
        Set<Long> projectIds = found.stream().map(Flow::getProjectId).collect(Collectors.toSet());
        Map<Long, String> projectNames =
                projects.findAllById(projectIds).stream().collect(Collectors.toMap(Project::getId, Project::getName));
        Map<Long, List<String>> managerNames = managers.findNames(projectIds);
        log.debug("User {} can open {} of {} other flows", caller.userId(), visibleIds.size(), found.size());
        return found.stream().collect(Collectors.toMap(Flow::getId, flow -> {
            boolean isVisible = visibleIds.contains(flow.getId());
            return new OtherFlow(
                    flow.getId(),
                    flow.getName(),
                    flow.getProjectId(),
                    projectNames.get(flow.getProjectId()),
                    isVisible,
                    isVisible ? List.of() : managerNames.getOrDefault(flow.getProjectId(), List.of()));
        }));
    }
}
