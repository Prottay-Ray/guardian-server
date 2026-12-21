package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.constant.FlowFields;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.model.Connector;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.responsedto.StageChangeResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDiffResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class VersionDiffMapper {

    private static final Map<String, Function<StageNode, Object>> STAGE_FIELDS = stageFields();

    private VersionDiffMapper() {}

    public static VersionDiffResponse toDiff(FlowGraph from, FlowGraph to) {
        Map<UUID, StageNode> before = byKey(from);
        Map<UUID, StageNode> after = byKey(to);
        return new VersionDiffResponse(
                changedSettings(from, to),
                absentFrom(before, to.stages()),
                absentFrom(after, from.stages()),
                changedStages(from.stages(), after),
                subtract(to.connectors(), from.connectors()),
                subtract(from.connectors(), to.connectors()));
    }

    private static List<String> changedSettings(FlowGraph from, FlowGraph to) {
        List<String> settings = new ArrayList<>();
        if (!from.contextPropagationEnabled().equals(to.contextPropagationEnabled())) {
            settings.add(FlowFields.CONTEXT_PROPAGATION_ENABLED);
        }
        if (from.enforcementMode() != to.enforcementMode()) {
            settings.add(FlowFields.ENFORCEMENT_MODE);
        }
        return settings;
    }

    private static List<StageNode> absentFrom(Map<UUID, StageNode> other, List<StageNode> stages) {
        return stages.stream()
                .filter(stage -> !other.containsKey(stage.stageKey()))
                .toList();
    }

    private static List<StageChangeResponse> changedStages(List<StageNode> stages, Map<UUID, StageNode> after) {
        return stages.stream()
                .filter(stage -> after.containsKey(stage.stageKey()))
                .map(stage -> compare(stage, after.get(stage.stageKey())))
                .filter(change -> !change.changedFields().isEmpty())
                .toList();
    }

    private static StageChangeResponse compare(StageNode from, StageNode to) {
        List<String> changed = STAGE_FIELDS.entrySet().stream()
                .filter(field -> !Objects.equals(
                        field.getValue().apply(from), field.getValue().apply(to)))
                .map(Map.Entry::getKey)
                .toList();
        return new StageChangeResponse(from.stageKey(), changed, from, to);
    }

    private static List<Connector> subtract(List<Connector> connectors, List<Connector> removed) {
        Set<Connector> excluded = new HashSet<>(removed);
        return connectors.stream()
                .filter(connector -> !excluded.contains(connector))
                .toList();
    }

    private static Map<UUID, StageNode> byKey(FlowGraph graph) {
        return graph.stages().stream().collect(Collectors.toMap(StageNode::stageKey, Function.identity()));
    }

    private static Map<String, Function<StageNode, Object>> stageFields() {
        Map<String, Function<StageNode, Object>> fields = new LinkedHashMap<>();
        fields.put(StageFields.NAME, StageNode::name);
        fields.put(StageFields.SERVICE_ID, StageNode::serviceId);
        fields.put(StageFields.TYPE, StageNode::type);
        fields.put(StageFields.CONTEXT_STORAGE_POLICY, StageNode::contextStoragePolicy);
        fields.put(StageFields.TTL_MS, StageNode::ttlMs);
        fields.put(StageFields.CONTEXT_WHITELIST, StageNode::contextWhitelist);
        fields.put(StageFields.IDENTIFIER, StageNode::identifier);
        fields.put(StageFields.VALIDATOR, StageNode::validator);
        fields.put(StageFields.POSITION, stage -> List.of(stage.positionX(), stage.positionY()));
        return fields;
    }
}
