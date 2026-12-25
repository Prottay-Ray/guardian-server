package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

// The published and the previous version are absent from the snapshot when they do not include the calling service.
public record FlowSummaryResponse(
        long id,
        String name,
        boolean enabled,
        EnforcementMode enforcementMode,
        long publishedVersionId,

        @Schema(description = "From when new runs use the published version")
        Instant effectiveAt,

        @Schema(description = "What new runs use until then, and afterwards if the published version cannot be used")
        @Nullable Long previousVersionId) {}
