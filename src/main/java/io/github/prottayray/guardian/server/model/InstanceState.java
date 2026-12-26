package io.github.prottayray.guardian.server.model;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/*
 * What an instance last said about itself. The type of its server-side storage is only kept, and null says that it has
 * none.
 */
public record InstanceState(@Nullable String serverSideStorage, List<VersionState> versions) {

    public record VersionState(UUID versionId, @Nullable String problem, List<UUID> unhandledStageKeys) {}

    public Optional<VersionState> of(UUID versionId) {
        return versions.stream()
                .filter(version -> version.versionId().equals(versionId))
                .findFirst();
    }
}
