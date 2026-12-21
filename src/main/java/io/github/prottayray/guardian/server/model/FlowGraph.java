package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/*
 * The editable content of a flow version, addressed by stage key rather than row ID.
 * Fields may be missing while a flow is being edited; the validators decide what is required when.
 */
public record FlowGraph(
        Boolean contextPropagationEnabled,
        EnforcementMode enforcementMode,
        @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull @Valid StageNode> stages,
        @Size(max = Limits.CONNECTORS_PER_FLOW) List<@NotNull @Valid Connector> connectors) {

    public FlowGraph {
        contextPropagationEnabled = Objects.requireNonNullElse(contextPropagationEnabled, true);
        enforcementMode = Objects.requireNonNullElse(enforcementMode, EnforcementMode.MONITOR);
        stages = Objects.requireNonNullElse(stages, List.of());
        connectors = Objects.requireNonNullElse(connectors, List.of());
    }

    public static FlowGraph empty() {
        return new FlowGraph(null, null, null, null);
    }

    public Set<UUID> stageKeys() {
        return stages.stream().map(StageNode::stageKey).collect(Collectors.toSet());
    }

    public Set<Long> serviceIds() {
        return stages.stream()
                .map(StageNode::serviceId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    public boolean hasDuplicateStageKeys() {
        return stageKeys().size() != stages.size();
    }

    // Removing a stage drops its connectors; nothing is reconnected automatically.
    public FlowGraph withoutDanglingConnectors() {
        Set<UUID> keys = stageKeys();
        List<Connector> connected = connectors.stream()
                .filter(connector -> keys.contains(connector.fromStageKey()) && keys.contains(connector.toStageKey()))
                .distinct()
                .toList();
        return new FlowGraph(contextPropagationEnabled, enforcementMode, stages, connected);
    }
}
