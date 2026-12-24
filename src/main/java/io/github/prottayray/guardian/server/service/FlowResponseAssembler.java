package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Loads what responses need beyond their own row, once for all rows of a list.
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowResponseAssembler {

    private final ProjectRepository projects;
    private final FlowVersionRepository versions;
    private final AccessLevelService accessLevels;
    private final PublicationResponseAssembler publications;

    public FlowResponse toResponse(Flow flow, SessionIdentity caller) {
        return forFlows(List.of(flow), caller).apply(flow);
    }

    public Function<Flow, FlowResponse> forFlows(List<Flow> rows, SessionIdentity caller) {
        List<Long> flowIds = rows.stream().map(Flow::getId).toList();
        Map<Long, FlowVersion> newest = versions.findNewest(flowIds).stream()
                .collect(Collectors.toMap(FlowVersion::getFlowId, Function.identity()));
        Map<Long, List<FlowSettingResponse>> settingsByFlow = publications.settingsByFlow(flowIds);
        Map<Long, AccessLevel> levels = accessLevels.onFlows(rows, caller);
        Set<Long> projectIds = rows.stream().map(Flow::getProjectId).collect(Collectors.toSet());
        Map<Long, ProjectSummaryResponse> projectsById = projects.findAllById(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, ProjectMapper::toSummary));
        log.debug("Loaded the versions and settings of {} flows", rows.size());
        return flow -> FlowMapper.toResponse(
                flow,
                projectsById.get(flow.getProjectId()),
                levels.get(flow.getId()),
                newest.get(flow.getId()),
                settingsByFlow.getOrDefault(flow.getId(), List.of()));
    }
}
