package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.InstanceProblem;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.PlannedPublication;
import io.github.prottayray.guardian.server.model.ServerStorageUse;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import java.util.Collection;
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

// Warns about what the connected instances of the services could not do with a version.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InstanceWarningService {

    private final AffectedInstanceService instances;

    // The settings are those that the flow has in the environment now.
    public List<PublicationWarningResponse> find(
            PlannedPublication planned,
            Collection<ManagedService> services,
            List<FlowSetting> current,
            PublicationCheckRequest request) {
        Set<Long> servicesWithStorage = findServicesWithStorage(planned.graph());
        List<PublicationWarningResponse> warnings = services.stream()
                .flatMap(service -> {
                    List<InstanceState> states = findStates(service, planned.environmentId(), current, request);
                    return Stream.of(
                                    servicesWithStorage.contains(service.getId())
                                            ? warnAboutStorage(service, states)
                                            : Optional.<PublicationWarningResponse>empty(),
                                    request.canEnforce()
                                            ? warnAboutMonitoring(service, planned.flowId(), states)
                                            : Optional.<PublicationWarningResponse>empty())
                            .flatMap(Optional::stream);
                })
                .toList();
        log.debug("Found {} warnings about instances of {} services", warnings.size(), services.size());
        return warnings;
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
        return warn(
                InstanceProblem.MONITORED_BY_SERVICE,
                service.getName() + " only monitors this flow, by its own configuration. So its requests are not "
                        + "blocked, also when the flow is enforced",
                service,
                instances.countMonitoring(flowId, states));
    }

    private static Optional<PublicationWarningResponse> warn(
            String code, String message, ManagedService service, int count) {
        return count == 0
                ? Optional.empty()
                : Optional.of(new PublicationWarningResponse(
                        code, message, service.getId(), service.getName(), count, null, null, null));
    }
}
