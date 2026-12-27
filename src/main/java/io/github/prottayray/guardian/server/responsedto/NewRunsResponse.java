package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record NewRunsResponse(
        List<String> audienceIds,

        @Schema(description = "Null when the flow does not run until the version starts") @Nullable Long versionId,

        @Nullable Integer version,

        @Schema(
                description =
                        "The mode that applies now: the less strict one of the version from before and the one that waits. Null without a version")
        @Nullable EnforcementMode enforcementMode) {}
