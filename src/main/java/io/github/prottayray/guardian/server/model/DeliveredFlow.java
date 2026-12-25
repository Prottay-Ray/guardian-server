package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// A flow with the setting that applies to a caller, and the versions the caller may load.
public record DeliveredFlow(
        long id,
        String name,
        boolean enabled,
        EnforcementMode enforcementMode,
        long publishedVersionId,
        Instant effectiveAt,
        @Nullable Long previousVersionId,
        List<Long> versionIds) {}
