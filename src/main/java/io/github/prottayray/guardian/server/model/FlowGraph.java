package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/*
 * The editable content of a flow version, addressed by stage key rather than row ID.
 * Fields may be missing while a flow is being edited; the validators decide what is required when.
 */
public record FlowGraph(
        Boolean contextPropagationEnabled,

        @Schema(
                description =
                        "Whether another enforced flow of the same project can allow a request for which this flow "
                                + "has no run. False when missing")
        Boolean sharesRequests,

        @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull @Valid StageNode> stages,
        @Size(max = Limits.CONNECTORS_PER_FLOW) List<@NotNull @Valid Connector> connectors) {

    private static final boolean KEEPS_CONTEXT = true;
    private static final boolean SHARES_REQUESTS = false;

    public FlowGraph {
        contextPropagationEnabled = Objects.requireNonNullElse(contextPropagationEnabled, KEEPS_CONTEXT);
        sharesRequests = Objects.requireNonNullElse(sharesRequests, SHARES_REQUESTS);
        connectors = Objects.requireNonNullElse(connectors, List.of());
        stages = resolveRepetitions(Objects.requireNonNullElse(stages, List.of()), connectors);
    }

    public static FlowGraph empty() {
        return new FlowGraph(KEEPS_CONTEXT, SHARES_REQUESTS, List.of(), List.of());
    }

    public static FlowGraph withDefaults(
            @Nullable Boolean contextPropagationEnabled,
            @Nullable Boolean sharesRequests,
            List<StageNode> stages,
            List<Connector> connectors) {
        return new FlowGraph(
                Objects.requireNonNullElse(contextPropagationEnabled, KEEPS_CONTEXT),
                Objects.requireNonNullElse(sharesRequests, SHARES_REQUESTS),
                stages,
                connectors);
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

    /*
     * A stage without a connector to itself cannot repeat, so a missing maximum means once there. Entries can still be
     * null here, because the request is checked after it was read.
     */
    private static List<StageNode> resolveRepetitions(List<StageNode> stages, List<Connector> connectors) {
        Set<UUID> repeating = connectors.stream()
                .filter(connector ->
                        connector != null && Objects.equals(connector.fromStageKey(), connector.toStageKey()))
                .map(Connector::fromStageKey)
                .collect(Collectors.toSet());
        return stages.stream()
                .map(stage -> stage == null || repeating.contains(stage.stageKey()) ? stage : stage.withoutRepetition())
                .toList();
    }

    // Removing a stage drops its connectors; nothing is reconnected automatically.
    public FlowGraph withoutDanglingConnectors() {
        Set<UUID> keys = stageKeys();
        List<Connector> connected = connectors.stream()
                .filter(connector -> keys.contains(connector.fromStageKey()) && keys.contains(connector.toStageKey()))
                .distinct()
                .toList();
        return new FlowGraph(contextPropagationEnabled, sharesRequests, stages, connected);
    }
}
