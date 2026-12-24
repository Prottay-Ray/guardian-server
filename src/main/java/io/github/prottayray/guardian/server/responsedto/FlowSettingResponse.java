package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Without audience IDs, the setting applies to the whole environment.
public record FlowSettingResponse(
        long id,
        long environmentId,
        List<String> audienceIds,
        long versionId,
        int version,
        EnforcementMode enforcementMode,
        boolean enabled,
        long revision,
        long publishedBy,
        @Nullable String publishedByName,
        Instant publishedAt,
        long modifiedBy,
        @Nullable String modifiedByName,
        Instant modifiedAt) {}
