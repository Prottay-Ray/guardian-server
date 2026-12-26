package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record StageActivityResponse(
        long settingId,
        UUID stageKey,
        @Nullable String stageName,
        long serviceId,

        @Schema(
                description =
                        "When an instance last reported a request to the stage in this environment, to about 5 minutes. Null when none did in the last 90 days")
        @Nullable Instant lastRequestAt) {}
