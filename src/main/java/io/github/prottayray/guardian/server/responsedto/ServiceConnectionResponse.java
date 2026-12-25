package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ServiceConnectionResponse(
        long environmentId,

        @Schema(description = "Instances that sent a request in the last 90 seconds")
        int connectedInstances,

        @Schema(description = "Null when there was no request in the last 30 days") @Nullable Instant lastSeenAt) {}
