package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// Everything that Redis knows about many flows, read at once.
public record InstanceReports(
        Map<ServiceEnvironment, List<SdkInstance>> connected,
        Map<ServiceEnvironment, Map<String, InstanceState>> states,
        Map<FlowEnvironment, Map<UUID, Instant>> lastRequests) {

    public List<InstanceState> statesOf(ServiceEnvironment place, List<SdkInstance> instances) {
        Map<String, InstanceState> known = states.getOrDefault(place, Map.of());
        return instances.stream()
                .map(instance -> known.get(instance.id()))
                .filter(Objects::nonNull)
                .toList();
    }
}
