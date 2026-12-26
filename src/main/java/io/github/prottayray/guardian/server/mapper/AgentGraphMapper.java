package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.AgentGraph;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.KeyedGraph;
import io.github.prottayray.guardian.server.model.StageLayout;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// Converts between the graph of the console and the one of coding agents.
public final class AgentGraphMapper {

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
        return new AgentGraph(graph.contextPropagationEnabled(), graph.sharesRequests(), stages, connectors);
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
        List<StageNode> stages = graph.stages().stream()
                .map(stage -> toNode(stage, keys.get(stage.stageKey())))
                .toList();
        Map<UUID, String> agentKeys =
                keys.entrySet().stream().collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey));
        FlowGraph unplaced =
                new FlowGraph(graph.contextPropagationEnabled(), graph.sharesRequests(), stages, connectors);
        return new KeyedGraph(StageLayout.arrange(unplaced, previous), agentKeys);
    }

    private static StageNode toNode(AgentGraph.Stage stage, UUID key) {
        return new StageNode(
                key,
                stage.serviceId(),
                stage.name(),
                StageType.API,
                stage.storagePolicy(),
                stage.ttlMs(),
                stage.contextWhitelist(),
                null,
                null,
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
