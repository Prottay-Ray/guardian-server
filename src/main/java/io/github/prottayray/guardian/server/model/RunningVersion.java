package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

public record RunningVersion(UUID randomId, FlowGraph graph, Map<Long, String> serviceNames) {

    public Stream<WatchedStage> stages(FlowEnvironment place) {
        return graph.stages().stream().map(stage -> WatchedStage.of(place, stage));
    }

    public ServiceReport report(
            ServiceEnvironment service,
            EnforcementMode mode,
            boolean started,
            List<SdkInstance> affected,
            InstanceReports known) {
        List<InstanceState> states = known.statesOf(service, affected);
        return new ServiceReport(
                service.serviceId(),
                Lookup.require(serviceNames, service.serviceId()),
                mode,
                started,
                affected.size(),
                states.size(),
                InstanceProblem.find(graph, randomId, service.serviceId(), mode, states));
    }
}
