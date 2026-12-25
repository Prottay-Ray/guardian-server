package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record ConfigurationPageResponse(
        String contractVersion,
        String snapshotId,

        @Schema(description = "When the server created this page. Not part of the snapshot ID")
        Instant deliveredAt,

        SdkEnvironmentResponse environment,
        @Nullable String audienceId,
        List<FlowVersionConfigurationResponse> items,
        @Nullable String nextCursor) {}
