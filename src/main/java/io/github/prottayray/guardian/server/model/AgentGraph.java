package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/*
 * The graph of a version as coding agents read and write it. A new stage can have any short key, because agents are bad
 * at inventing UUIDs. Positions are left out, because agents do not see the drawing.
 */
public record AgentGraph(
        @Nullable Boolean contextPropagationEnabled,
        @Nullable Boolean sharesRequests,
        @NotNull @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull @Valid Stage> stages,
        @NotNull @Size(max = Limits.CONNECTORS_PER_FLOW) List<@NotNull @Valid Connection> connectors) {

    public record Stage(
            @NotBlank @Size(max = Limits.NAME_LENGTH) String stageKey,
            @Nullable Long serviceId,
            @Nullable String name,
            @Nullable StoragePolicy storagePolicy,
            @Nullable Long ttlMs,
            @Nullable List<@NotNull String> contextKeys,
            @Nullable IdentifierSpec identifier,
            @Nullable ValidatorSpec validator) {}

    public record Connection(
            @NotBlank String fromStageKey, @NotBlank String toStageKey) {}

    public AgentGraph {
        connectors = Objects.requireNonNullElse(connectors, List.of());
    }
}
