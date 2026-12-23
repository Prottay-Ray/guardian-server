package io.github.prottayray.guardian.server.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class FlowTopology {

    private final Set<UUID> stageKeys;
    private final Map<UUID, Set<UUID>> successors;
    private final Map<UUID, Set<UUID>> predecessors;

    public FlowTopology(FlowGraph graph) {
        stageKeys =
                graph.stages().stream().map(StageNode::stageKey).collect(Collectors.toCollection(LinkedHashSet::new));
        successors = adjacency(graph.connectors(), Connector::fromStageKey, Connector::toStageKey);
        predecessors = adjacency(graph.connectors(), Connector::toStageKey, Connector::fromStageKey);
    }

    public boolean isStart(UUID stageKey) {
        return predecessorsOf(stageKey).isEmpty() && !successorsOf(stageKey).isEmpty();
    }

    public boolean isEnd(UUID stageKey) {
        return successorsOf(stageKey).isEmpty() && !predecessorsOf(stageKey).isEmpty();
    }

    public boolean hasSelfConnector(UUID stageKey) {
        return successorsOf(stageKey).contains(stageKey);
    }

    public Set<UUID> predecessorsOf(UUID stageKey) {
        return predecessors.getOrDefault(stageKey, Set.of());
    }

    public List<UUID> starts() {
        return stageKeys.stream().filter(this::isStart).toList();
    }

    public List<UUID> ends() {
        return stageKeys.stream().filter(this::isEnd).toList();
    }

    public List<UUID> unreachableFrom(List<UUID> starts) {
        return missingFrom(traverse(starts, successors));
    }

    public List<UUID> unableToReach(List<UUID> ends) {
        return missingFrom(traverse(ends, predecessors));
    }

    private Set<UUID> successorsOf(UUID stageKey) {
        return successors.getOrDefault(stageKey, Set.of());
    }

    private List<UUID> missingFrom(Set<UUID> reached) {
        return stageKeys.stream().filter(key -> !reached.contains(key)).toList();
    }

    private static Set<UUID> traverse(List<UUID> origins, Map<UUID, Set<UUID>> edges) {
        Set<UUID> reached = new HashSet<>(origins);
        Deque<UUID> pending = new ArrayDeque<>(origins);
        while (!pending.isEmpty()) {
            edges.getOrDefault(pending.pop(), Set.of()).stream()
                    .filter(reached::add)
                    .forEach(pending::push);
        }
        return reached;
    }

    private static Map<UUID, Set<UUID>> adjacency(
            List<Connector> connectors, Function<Connector, UUID> key, Function<Connector, UUID> value) {
        return connectors.stream().collect(Collectors.groupingBy(key, Collectors.mapping(value, Collectors.toSet())));
    }
}
