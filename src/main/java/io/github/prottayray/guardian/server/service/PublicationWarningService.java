package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.InstanceProblemMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServerStorageUse;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.responsedto.PublicationCheckResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Says before a version is published what its connected instances could not do with it.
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
    private final AffectedInstanceService instances;

    public PublicationCheckResponse check(
            long flowId, long environmentId, long versionId, Collection<String> audienceIds, Caller caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        FlowVersion version = versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        FlowGraph graph = graphs.read(version);
        Set<UUID> needStorage = ServerStorageUse.stagesThatNeedIt(graph);
        Set<Long> serviceIds = graph.stages().stream()
                .filter(stage -> needStorage.contains(stage.stageKey()))
                .map(StageNode::serviceId)
                .collect(Collectors.toSet());
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        List<PublicationWarningResponse> warnings = services.findAllById(serviceIds).stream()
                .flatMap(service -> warn(service, environmentId, audienceIds, current).stream())
                .toList();
        log.debug("Found {} warnings for version {} in environment {}", warnings.size(), versionId, environmentId);
        return new PublicationCheckResponse(warnings);
    }

    private Optional<PublicationWarningResponse> warn(
            ManagedService service, long environmentId, Collection<String> audienceIds, List<FlowSetting> current) {
        ServiceEnvironment place = new ServiceEnvironment(service.getId(), environmentId);
        List<SdkInstance> affected = instances.findPlanned(place, current, audienceIds);
        int withoutStorage = InstanceProblemMapper.countWithoutServerStorage(instances.findStates(place, affected));
        return withoutStorage == 0
                ? Optional.empty()
                : Optional.of(new PublicationWarningResponse(
                        InstanceProblemMapper.SERVER_STORAGE_MISSING,
                        "The flow needs server-side storage, but instances of " + service.getName()
                                + " have none. When the flow is enforced, they answer its requests with 503. Set "
                                + "guardian.redis.url for the service first",
                        service.getId(),
                        service.getName(),
                        withoutStorage));
    }
}
