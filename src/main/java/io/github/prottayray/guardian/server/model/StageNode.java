package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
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
        @Nullable StoragePolicy storagePolicy,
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

    StageNode withoutRepetition() {
        ValidatorSpec once = validator == null ? null : validator.withoutRepetition();
        return Objects.equals(once, validator)
                ? this
                : new StageNode(
                        stageKey,
                        serviceId,
                        name,
                        type,
                        storagePolicy,
                        ttlMs,
                        contextWhitelist,
                        positionX,
                        positionY,
                        identifier,
                        once);
    }

    StageNode at(double newX, double newY) {
        return new StageNode(
                stageKey,
                serviceId,
                name,
                type,
                storagePolicy,
                ttlMs,
                contextWhitelist,
                newX,
                newY,
                identifier,
                validator);
    }

    public ValidatorSpec validatorOrDefault() {
        return Objects.requireNonNullElse(validator, ValidatorSpec.DEFAULT);
    }

    public boolean keepsRunOnServer() {
        return storagePolicy == StoragePolicy.SERVER;
    }
}
