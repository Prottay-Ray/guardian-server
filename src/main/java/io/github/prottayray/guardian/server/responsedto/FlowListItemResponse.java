package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record FlowListItemResponse(
        long id,
        String name,
        @Nullable String description,
        FlowStatus status,
        ProjectSummaryResponse project,
        AccessLevel accessLevel,
        VersionSummaryResponse newestVersion,
        List<FlowSettingResponse> settings,
        Instant createdAt,
        Instant modifiedAt,

        @Schema(
                description =
                        "One entry for each environment where the flow is on, over all of its settings there. Null when "
                                + "the server could not find out, so nothing is known")
        @Nullable List<FlowHealthResponse> health) {}
