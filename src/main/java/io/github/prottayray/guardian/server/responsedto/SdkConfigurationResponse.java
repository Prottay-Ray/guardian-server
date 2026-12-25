package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record SdkConfigurationResponse(
        String contractVersion,

        @Schema(description = "Identifies everything in this answer except deliveredAt")
        String snapshotId,

        @Schema(description = "When the server created this answer")
        Instant deliveredAt,

        SdkEnvironmentResponse environment,
        @Nullable String audienceId,
        List<FlowConfigurationResponse> flows) {}
