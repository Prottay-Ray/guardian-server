package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/*
 * Calculates how long a run of a flow can last: the longest way through its stages, each with its TTL times its
 * repetitions. Services keep a replaced version for that long, so the result may be too long, but never too short.
 */
public final class LongestRun {

    private final FlowTopology topology;
    private final Map<UUID, StageNode> stages = new HashMap<>();
    // A stage that is still being calculated has the longest time, which is right for a loop.
    private final Map<UUID, Long> longestFrom = new HashMap<>();

    private LongestRun(FlowGraph graph) {
        topology = new FlowTopology(graph);
        graph.stages().forEach(stage -> stages.put(stage.stageKey(), stage));
    }

    public static long millisOf(FlowGraph graph) {
        LongestRun run = new LongestRun(graph);
        return run.stages.keySet().stream().mapToLong(run::from).max().orElse(0);
    }

    private long from(UUID stageKey) {
        Long known = longestFrom.putIfAbsent(stageKey, Limits.RUN_MS);
        if (known != null) {
            return known;
        }
        long next = topology.successorsOf(stageKey).stream()
                .filter(successor -> !successor.equals(stageKey))
                .mapToLong(this::from)
                .max()
                .orElse(0);
        long longest = Math.min(Limits.RUN_MS, stayAt(Lookup.require(stages, stageKey)) + next);
        longestFrom.put(stageKey, longest);
        return longest;
    }

    // How long the next request can come after the stage. Nothing comes after a last one, which has no TTL.
    private long stayAt(StageNode stage) {
        UUID stageKey = stage.stageKey();
        if (stage.ttlMs() == null) {
            return topology.successorsOf(stageKey).isEmpty() ? 0 : Limits.RUN_MS;
        }
        long ttl = Math.min(Limits.RUN_MS, stage.ttlMs());
        if (!topology.hasSelfConnector(stageKey)) {
            return ttl;
        }
        // Null means any number of times. The product cannot overflow, because both are small enough.
        Integer times = stage.validatorOrDefault().repeatMax();
        return Objects.isNull(times) ? Limits.RUN_MS : Math.min(Limits.RUN_MS, ttl * times);
    }
}
