package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// The access level is the caller's own, from the project or the flow.
public record FlowResponse(
        long id,
        String name,
        @Nullable String description,
        FlowStatus status,
        ProjectSummaryResponse project,
        AccessLevel accessLevel,
        VersionSummaryResponse newestVersion,
        List<FlowSettingResponse> settings,
        Instant createdAt,
        Instant modifiedAt) {}
