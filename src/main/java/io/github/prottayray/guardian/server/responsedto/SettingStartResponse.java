package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.StartState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record SettingStartResponse(
        StartState state,

        @Schema(description = "When the version began to wait. The same as startedAt when it did not have to")
        Instant waitingSince,

        @Nullable Instant startedAt,

        @Schema(description = "Whether the version waits for longer than 5 minutes")
        boolean late,

        @Schema(
                description =
                        "What new runs use now. One entry for all audiences with the same, and one without audience IDs for the whole environment")
        List<NewRunsResponse> newRuns) {}
