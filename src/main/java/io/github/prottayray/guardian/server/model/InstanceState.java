package io.github.prottayray.guardian.server.model;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What an instance last said about itself.
public record InstanceState(boolean hasRedis, List<VersionState> versions) {

    public record VersionState(UUID versionId, @Nullable String problem, List<UUID> unhandledStageKeys) {}

    public Optional<VersionState> of(UUID versionId) {
        return versions.stream()
                .filter(version -> version.versionId().equals(versionId))
                .findFirst();
    }
}
