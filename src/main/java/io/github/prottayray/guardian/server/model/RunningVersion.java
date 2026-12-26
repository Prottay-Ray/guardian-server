package io.github.prottayray.guardian.server.model;

import java.util.List;
import java.util.Map;
import java.util.UUID;

// What instances say about a version is compared with this. The names belong to the IDs of its services.
public record RunningVersion(UUID randomId, FlowGraph graph, Map<Long, String> serviceNames) {

    public ServiceReport report(ServiceEnvironment service, List<SdkInstance> affected, InstanceReports known) {
        List<InstanceState> states = known.statesOf(service, affected);
        return new ServiceReport(
                service.serviceId(),
                serviceNames.get(service.serviceId()),
                affected.size(),
                states.size(),
                InstanceProblem.find(graph, randomId, service.serviceId(), states));
    }
}
