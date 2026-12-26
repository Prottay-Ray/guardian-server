package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record FlowConfigurationResponse(
        long id,

        @Schema(description = "Flows only share requests with flows of the same project")
        long projectId,

        String name,
        boolean enabled,
        EnforcementMode enforcementMode,

        @Schema(description = "Not among the version IDs when this version no longer includes the calling service")
        UUID publishedVersionId,

        @Schema(description = "From when new runs use the published version")
        Instant effectiveAt,

        @Schema(description = "What new runs use until then, and afterwards if the published version cannot be used")
        @Nullable UUID previousVersionId,

        @Schema(
                description =
                        "The versions that a run can still use and that include the calling service, newest first")
        List<UUID> versionIds) {}
