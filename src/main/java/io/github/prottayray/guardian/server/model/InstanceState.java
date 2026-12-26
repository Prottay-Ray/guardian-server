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

    // Whether it uses an older version is only known together with a problem, and not from every SDK.
    public record VersionState(
            UUID versionId,
            @Nullable String problem,
            @Nullable Boolean usesOlderVersion,
            boolean monitoredByService,
            List<UUID> unhandledStageKeys) {}

    public List<UUID> monitoredVersionIds() {
        return versions.stream()
                .filter(VersionState::monitoredByService)
                .map(VersionState::versionId)
                .toList();
    }

    public Optional<VersionState> of(UUID versionId) {
        return versions.stream()
                .filter(version -> version.versionId().equals(versionId))
                .findFirst();
    }
}
