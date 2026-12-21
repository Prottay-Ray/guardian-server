package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ContextStoragePolicy;
import io.github.prottayray.guardian.server.enums.StageType;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record StageNode(
        @NotNull UUID stageKey,
        Long serviceId,
        String name,
        StageType type,
        ContextStoragePolicy contextStoragePolicy,
        Long ttlMs,
        List<String> contextWhitelist,
        Double positionX,
        Double positionY,
        IdentifierSpec identifier,
        ValidatorSpec validator) {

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
