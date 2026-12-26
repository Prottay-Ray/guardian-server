package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A flow with the setting that applies to a caller, and the versions the caller may load.
public record DeliveredFlow(
        long id,
        long projectId,
        String name,
        boolean enabled,
        EnforcementMode enforcementMode,
        UUID publishedVersionId,
        Instant effectiveAt,
        @Nullable UUID previousVersionId,
        List<UUID> versionIds) {}
