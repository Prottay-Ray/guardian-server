package io.github.prottayray.guardian.server.model;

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
        @Nullable StoragePolicy storagePolicy,
        @Nullable Long ttlMs,
        @Nullable List<@NotNull String> contextKeys,
        Double positionX,
        Double positionY,
        @Nullable IdentifierSpec identifier,
        @Nullable ValidatorSpec validator) {

    public StageNode {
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
                        storagePolicy,
                        ttlMs,
                        contextKeys,
                        positionX,
                        positionY,
                        identifier,
                        once);
    }

    StageNode at(double newX, double newY) {
        return new StageNode(
                stageKey, serviceId, name, storagePolicy, ttlMs, contextKeys, newX, newY, identifier, validator);
    }

    public ValidatorSpec validatorOrDefault() {
        return Objects.requireNonNullElse(validator, ValidatorSpec.DEFAULT);
    }

    /*
     * A draft can lack what the methods below return, so they are only for stages that were checked before:
     * DraftValidator requires a name and a service, the rules for finalizing require the others, and RunProgress asks for
     * the storage.
     */
    public long requiredServiceId() {
        return Objects.requireNonNull(serviceId);
    }

    public String requiredName() {
        return Objects.requireNonNull(name);
    }

    public IdentifierSpec requiredIdentifier() {
        return Objects.requireNonNull(identifier);
    }

    public StoragePolicy requiredStoragePolicy() {
        return Objects.requireNonNull(storagePolicy);
    }

    public long requiredTtlMs() {
        return Objects.requireNonNull(ttlMs);
    }

    public boolean keepsRunOnServer() {
        return storagePolicy == StoragePolicy.SERVER;
    }
}
