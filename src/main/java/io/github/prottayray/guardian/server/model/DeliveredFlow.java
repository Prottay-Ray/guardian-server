package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DeliveredFlow(
        long id,
        long projectId,
        String name,
        boolean enabled,
        EnforcementMode enforcementMode,
        @Nullable UUID publishedVersionId,
        @Nullable UUID nextVersionId,
        @Nullable UUID previousVersionId,
        List<UUID> versionIds) {}
