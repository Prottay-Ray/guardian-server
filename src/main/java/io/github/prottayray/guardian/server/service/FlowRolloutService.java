package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.StageActivityMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.InstanceStateRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.responsedto.FlowRolloutResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceRolloutResponse;
import io.github.prottayray.guardian.server.responsedto.StageActivityResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Says how far a change of a flow has reached the running services.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FlowRolloutService {

    private final AccessService access;
    private final EnvironmentRepository environments;
    private final FlowSettingRepository settings;
    private final ManagedServiceRepository services;
    private final FlowVersionRepository versions;
    private final ServiceRolloutService serviceRollouts;
    private final SettingRolloutService settingRollouts;
    private final InstanceStateRepository states;
    private final FlowGraphReader graphs;

    public FlowRolloutResponse get(long flowId, long environmentId, Caller caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        List<ServiceRolloutResponse> rollout = new ArrayList<>();
        Map<Long, FlowGraph> graphsBySetting = new LinkedHashMap<>();
        for (FlowSetting setting : current) {
            FlowVersion version = versions.findById(setting.getFlowVersionId()).orElseThrow();
            FlowGraph graph = graphs.read(version);
            graphsBySetting.put(setting.getId(), graph);
            services.findByVersion(version.getId())
                    .forEach(service ->
                            rollout.add(serviceRollouts.summarize(current, setting, service, version, graph)));
        }
        List<StageActivityResponse> stages = findActivity(new FlowEnvironment(flowId, environmentId), graphsBySetting);
        log.debug("Found {} services of flow {} in environment {}", rollout.size(), flowId, environmentId);
        return new FlowRolloutResponse(settingRollouts.summarize(current, caller), rollout, stages);
    }

    private List<StageActivityResponse> findActivity(FlowEnvironment place, Map<Long, FlowGraph> graphsBySetting) {
        Map<WatchedStage, Instant> lastRequests = states.findLastRequests(graphsBySetting.values().stream()
                .flatMap(graph -> graph.stages().stream())
                .map(stage -> WatchedStage.of(place, stage))
                .distinct()
                .toList());
        return graphsBySetting.entrySet().stream()
                .flatMap(entry ->
                        StageActivityMapper.toResponses(entry.getKey(), place, entry.getValue(), lastRequests).stream())
                .toList();
    }
}
