package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.InstanceProblem;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.ServerStorageUse;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.responsedto.PublicationCheckResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
            long flowId, long environmentId, PublicationCheckRequest request, Caller caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        if (!environments.existsById(environmentId)) {
            throw new ResourceNotFoundException("Environment");
        }
        FlowVersion version = versions.findByIdAndFlowId(request.versionId(), flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        FlowGraph graph = graphs.read(version);
        Set<Long> servicesWithStorage = findServicesWithStorage(graph);
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        List<PublicationWarningResponse> warnings = services.findAllById(graph.serviceIds()).stream()
                .flatMap(service -> {
                    List<InstanceState> states = findStates(service, environmentId, current, request);
                    return Stream.of(
                                    servicesWithStorage.contains(service.getId())
                                            ? warnAboutStorage(service, states)
                                            : Optional.<PublicationWarningResponse>empty(),
                                    request.canEnforce()
                                            ? warnAboutMonitoring(service, flowId, states)
                                            : Optional.<PublicationWarningResponse>empty())
                            .flatMap(Optional::stream);
                })
                .toList();
        log.debug(
                "Found {} warnings for version {} in environment {}", warnings.size(), version.getId(), environmentId);
        return new PublicationCheckResponse(warnings);
    }

    private static Set<Long> findServicesWithStorage(FlowGraph graph) {
        Set<UUID> stageKeys = ServerStorageUse.stagesThatNeedIt(graph);
        return graph.stages().stream()
                .filter(stage -> stageKeys.contains(stage.stageKey()))
                .map(StageNode::serviceId)
                .collect(Collectors.toSet());
    }

    private List<InstanceState> findStates(
            ManagedService service, long environmentId, List<FlowSetting> current, PublicationCheckRequest request) {
        ServiceEnvironment place = new ServiceEnvironment(service.getId(), environmentId);
        return instances.findStates(place, instances.findPlanned(place, current, request.audienceIds()));
    }

    private static Optional<PublicationWarningResponse> warnAboutStorage(
            ManagedService service, List<InstanceState> states) {
        return warn(
                InstanceProblem.SERVER_STORAGE_MISSING,
                "The flow needs server-side storage, but instances of " + service.getName()
                        + " have none. When the flow is enforced, they answer its requests with 503. Set "
                        + "guardian.redis.url for the service first",
                service,
                InstanceProblem.countWithoutServerStorage(states));
    }

    // Instances say this about the versions that they have, so nothing is known before the first publication.
    private Optional<PublicationWarningResponse> warnAboutMonitoring(
            ManagedService service, long flowId, List<InstanceState> states) {
        Set<UUID> monitored = states.stream()
                .flatMap(state -> state.monitoredVersionIds().stream())
                .collect(Collectors.toSet());
        Set<UUID> ofFlow = monitored.isEmpty() ? Set.of() : versions.findRandomIdsOfFlow(flowId, monitored);
        return warn(
                InstanceProblem.MONITORED_BY_SERVICE,
                service.getName() + " only monitors this flow, by its own configuration. So its requests are not "
                        + "blocked, also when the flow is enforced",
                service,
                (int) states.stream()
                        .filter(state -> state.monitoredVersionIds().stream().anyMatch(ofFlow::contains))
                        .count());
    }

    private static Optional<PublicationWarningResponse> warn(
            String code, String message, ManagedService service, int count) {
        return count == 0
                ? Optional.empty()
                : Optional.of(new PublicationWarningResponse(code, message, service.getId(), service.getName(), count));
    }
}
