package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.AudienceScope;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.PlannedPublication;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.responsedto.PublicationCheckResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Says before a version is published what would not work: in its connected instances, or because of other flows.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicationWarningService {

    private final AccessService access;
    private final EnvironmentRepository environments;
    private final FlowSettingRepository settings;
    private final FlowVersionRepository versions;
    private final ManagedServiceRepository services;
    private final FlowGraphReader graphs;
    private final InstanceWarningService instanceWarnings;
    private final OtherFlowWarningService otherFlowWarnings;

    public PublicationCheckResponse check(
            long flowId, long environmentId, PublicationCheckRequest request, Caller caller) {
        Flow flow = access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        FlowVersion version = versions.findByIdAndFlowId(request.versionId(), flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        FlowGraph graph = graphs.read(version);
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        PlannedPublication planned =
                new PlannedPublication(flowId, flow.getProjectId(), graph, environmentId, scopeOf(request, current));
        List<ManagedService> used = services.findAllById(graph.serviceIds());
        List<PublicationWarningResponse> warnings =
                new ArrayList<>(instanceWarnings.find(planned, used, current, request));
        if (request.checksRequests()) {
            warnings.addAll(otherFlowWarnings.find(
                    planned,
                    used.stream().collect(Collectors.toMap(ManagedService::getId, ManagedService::getName)),
                    caller));
        }
        log.debug(
                "Found {} warnings for version {} in environment {}", warnings.size(), version.getId(), environmentId);
        return new PublicationCheckResponse(warnings);
    }

    // An audience with a setting of its own keeps it when somebody publishes to the whole environment.
    private static AudienceScope scopeOf(PublicationCheckRequest request, List<FlowSetting> current) {
        return AudienceScope.of(
                request.audienceIds(),
                current.stream()
                        .map(setting -> setting.getState().audienceIds())
                        .toList());
    }
}
