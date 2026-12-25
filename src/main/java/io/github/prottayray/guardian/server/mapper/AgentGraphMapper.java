package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.AgentGraph;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.KeyedGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// Converts between the graph of the console and the one of coding agents.
public final class AgentGraphMapper {

    private static final double COLUMN_WIDTH = 320;
    private static final double ROW_HEIGHT = 160;

    private AgentGraphMapper() {}

    public static AgentGraph toAgentGraph(FlowGraph graph) {
        List<AgentGraph.Stage> stages = graph.stages().stream()
                .map(stage -> new AgentGraph.Stage(
                        stage.stageKey().toString(),
                        stage.serviceId(),
                        stage.name(),
                        stage.storagePolicy(),
                        stage.ttlMs(),
                        stage.contextWhitelist(),
                        stage.identifier(),
                        stage.validator()))
                .toList();
        List<AgentGraph.Connection> connectors = graph.connectors().stream()
                .map(connector -> new AgentGraph.Connection(
                        connector.fromStageKey().toString(),
                        connector.toStageKey().toString()))
                .toList();
        return new AgentGraph(graph.contextPropagationEnabled(), stages, connectors);
    }

    // Stages of the previous graph keep their key and place. New ones get a key, and a place below all others.
    public static KeyedGraph toFlowGraph(AgentGraph graph, FlowGraph previous) {
        Map<UUID, StageNode> known =
                previous.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
        Map<String, UUID> keys = new LinkedHashMap<>();
        for (AgentGraph.Stage stage : graph.stages()) {
            UUID existing = findKnown(stage.stageKey(), known);
            if (keys.putIfAbsent(stage.stageKey(), existing == null ? UUID.randomUUID() : existing) != null) {
                throw invalid("The stage key \"" + stage.stageKey() + "\" is used twice");
            }
        }
        List<Connector> connectors = graph.connectors().stream()
                .map(connector -> new Connector(
                        requireKey(connector.fromStageKey(), keys), requireKey(connector.toStageKey(), keys)))
                .distinct()
                .toList();
        List<StageNode> stages = place(graph, keys, known, connectors);
        Map<UUID, String> agentKeys =
                keys.entrySet().stream().collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey));
        return new KeyedGraph(new FlowGraph(graph.contextPropagationEnabled(), stages, connectors), agentKeys);
    }

    private static List<StageNode> place(
            AgentGraph graph, Map<String, UUID> keys, Map<UUID, StageNode> known, List<Connector> connectors) {
        Map<UUID, Integer> columns = columnsOf(keys, connectors);
        double top = known.values().stream()
                .mapToDouble(stage -> stage.positionY() + ROW_HEIGHT)
                .max()
                .orElse(0);
        Map<Integer, Integer> rowsByColumn = new HashMap<>();
        return graph.stages().stream()
                .map(stage -> {
                    UUID key = keys.get(stage.stageKey());
                    StageNode existing = known.get(key);
                    if (existing != null) {
                        return toNode(stage, key, existing.positionX(), existing.positionY());
                    }
                    int column = columns.get(key);
                    int row = rowsByColumn.merge(column, 1, Integer::sum) - 1;
                    return toNode(stage, key, column * COLUMN_WIDTH, top + row * ROW_HEIGHT);
                })
                .toList();
    }

    // How many steps a stage is away from the start. A stage that cannot be reached is drawn first.
    private static Map<UUID, Integer> columnsOf(Map<String, UUID> keys, List<Connector> connectors) {
        Map<UUID, Integer> columns = new HashMap<>();
        Deque<UUID> open = new ArrayDeque<>();
        keys.values().stream()
                .filter(key -> connectors.stream()
                        .noneMatch(connector -> connector.toStageKey().equals(key)
                                && !connector.fromStageKey().equals(key)))
                .forEach(key -> {
                    columns.put(key, 0);
                    open.add(key);
                });
        while (!open.isEmpty()) {
            UUID current = open.remove();
            connectors.stream()
                    .filter(connector -> connector.fromStageKey().equals(current))
                    .map(Connector::toStageKey)
                    .filter(next -> columns.putIfAbsent(next, columns.get(current) + 1) == null)
                    .forEach(open::add);
        }
        keys.values().forEach(key -> columns.putIfAbsent(key, 0));
        return columns;
    }

    private static StageNode toNode(AgentGraph.Stage stage, UUID key, double positionX, double positionY) {
        return new StageNode(
                key,
                stage.serviceId(),
                stage.name(),
                StageType.API,
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                positionX,
                positionY,
                stage.identifier(),
                stage.validator());
    }

    private static @Nullable UUID findKnown(String agentKey, Map<UUID, StageNode> known) {
        return known.keySet().stream()
                .filter(key -> key.toString().equals(agentKey))
                .findFirst()
                .orElse(null);
    }

    private static UUID requireKey(String agentKey, Map<String, UUID> keys) {
        UUID key = keys.get(agentKey);
        if (key == null) {
            throw invalid("A connector names the stage \"" + agentKey + "\", which is not in the graph");
        }
        return key;
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_REQUEST, message);
    }
}
