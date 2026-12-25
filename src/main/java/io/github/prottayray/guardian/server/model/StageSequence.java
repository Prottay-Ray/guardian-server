package io.github.prottayray.guardian.server.model;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

/*
 * The stages from the first one on, each after those that lead to it. Of several that could be next, it is the one with
 * the lower key, so that the same graph always gives the same order.
 */
public final class StageSequence {

    private final FlowTopology topology;
    private final Set<UUID> ordered = new LinkedHashSet<>();

    private StageSequence(FlowTopology topology) {
        this.topology = topology;
    }

    public static List<UUID> of(FlowGraph graph) {
        // The keys are compared as people read them. UUID compares them as signed numbers.
        SortedSet<UUID> waiting = new TreeSet<>(Comparator.comparing(UUID::toString));
        waiting.addAll(graph.stageKeys());
        StageSequence sequence = new StageSequence(new FlowTopology(graph));
        while (!waiting.isEmpty()) {
            UUID next = sequence.nextOf(waiting);
            waiting.remove(next);
            sequence.ordered.add(next);
        }
        return List.copyOf(sequence.ordered);
    }

    private UUID nextOf(SortedSet<UUID> waiting) {
        return waiting.stream()
                .filter(this::hasAllBefore)
                .findFirst()
                // Every stage that is left waits for a later one, which leads back to it.
                .or(() -> waiting.stream().filter(this::hasAnyBefore).findFirst())
                .orElseGet(waiting::first);
    }

    private boolean hasAllBefore(UUID stageKey) {
        Set<UUID> others = new HashSet<>(topology.predecessorsOf(stageKey));
        others.remove(stageKey);
        return ordered.containsAll(others);
    }

    private boolean hasAnyBefore(UUID stageKey) {
        return !Collections.disjoint(ordered, topology.predecessorsOf(stageKey));
    }
}
