package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ContextStoragePolicy;
import io.github.prottayray.guardian.server.enums.StageType;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record StageNode(
        @NotNull UUID stageKey,
        @Nullable Long serviceId,
        @Nullable String name,
        StageType type,
        @Nullable ContextStoragePolicy contextStoragePolicy,
        @Nullable Long ttlMs,
        @Nullable List<String> contextWhitelist,
        Double positionX,
        Double positionY,
        @Nullable IdentifierSpec identifier,
        @Nullable ValidatorSpec validator) {

    public StageNode {
        type = Objects.requireNonNullElse(type, StageType.API);
        positionX = Objects.requireNonNullElse(positionX, 0.0);
        positionY = Objects.requireNonNullElse(positionY, 0.0);
    }

    public ValidatorSpec validatorOrDefault() {
        return Objects.requireNonNullElse(validator, ValidatorSpec.DEFAULT);
    }

    public boolean storesContextOnServer() {
        return contextStoragePolicy == ContextStoragePolicy.SERVER;
    }
}
