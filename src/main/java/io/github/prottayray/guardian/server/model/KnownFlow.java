package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// What an instance knows about a flow, with all versions that it has.
public record KnownFlow(
        long flowId,
        @Nullable UUID publishedVersionId,
        @Nullable UUID nextVersionId,
        EnforcementMode enforcementMode,
        boolean enabled,
        List<UUID> versionIds) {}
