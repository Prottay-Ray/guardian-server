package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/*
 * Finds the instances that cannot start runs with a version of a flow yet. It waits, or waited, from and until these
 * times. The snapshots say what the instances confirmed.
 */
public record VersionCheck(
        long flowId,
        RunningVersion version,
        InstanceReports told,
        Map<String, List<KnownFlow>> snapshots,
        Instant from,
        Instant until) {

    // Both lists only have the instances that the setting is for.
    public ServiceReadiness ofService(ServiceEnvironment place, List<SdkInstance> connected, List<SdkInstance> gone) {
        Map<String, InstanceState> states = told.states().getOrDefault(place, Map.of());
        Set<Long> needStorage = ServerStorageUse.servicesThatNeedIt(version.graph());
        boolean needsStorage = needStorage.contains(place.serviceId());
        return new ServiceReadiness(
                place.serviceId(),
                Lookup.require(version.serviceNames(), place.serviceId()),
                connected.size(),
                connected.stream()
                        .flatMap(instance -> findMissing(instance, needsStorage, states.get(instance.id())).stream())
                        .toList(),
                gone.stream()
                        .filter(instance -> instance.wasLostBetween(from, until))
                        .map(SdkInstance::id)
                        .toList());
    }

    // What it said about the version counts first: an instance that cannot use a version never confirms it.
    private Optional<MissingInstance> findMissing(
            SdkInstance instance, boolean needsStorage, @Nullable InstanceState state) {
        String obstacle = InstanceProblem.findObstacle(version.randomId(), needsStorage, state);
        boolean silent = obstacle == null || InstanceProblem.NOT_REPORTED.equals(obstacle);
        String reason = silent && !hasConfirmed(instance) ? InstanceProblem.NOT_CONFIRMED : obstacle;
        return Optional.ofNullable(reason).map(text -> new MissingInstance(instance.id(), text));
    }

    private boolean hasConfirmed(SdkInstance instance) {
        return Objects.nonNull(instance.snapshotId())
                && snapshots.getOrDefault(instance.snapshotId(), List.of()).stream()
                        .anyMatch(flow ->
                                flow.flowId() == flowId && flow.versionIds().contains(version.randomId()));
    }
}
