package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.StageActivityMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
    private final InstanceStateRepository states;
    private final FlowGraphReader graphs;

    public FlowRolloutResponse get(long flowId, long environmentId, Caller caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        Map<UUID, Instant> lastRequests = states.findLastRequests(environmentId, flowId);
        List<ServiceRolloutResponse> rollout = new ArrayList<>();
        List<StageActivityResponse> stages = new ArrayList<>();
        for (FlowSetting setting : current) {
            FlowVersion version = versions.findById(setting.getFlowVersionId()).orElseThrow();
            FlowGraph graph = graphs.read(version);
            services.findByVersion(version.getId())
                    .forEach(service ->
                            rollout.add(serviceRollouts.summarize(current, setting, service, version, graph)));
            stages.addAll(StageActivityMapper.toResponses(setting.getId(), graph, lastRequests));
        }
        log.debug("Found {} services of flow {} in environment {}", rollout.size(), flowId, environmentId);
        return new FlowRolloutResponse(rollout, stages);
    }
}
