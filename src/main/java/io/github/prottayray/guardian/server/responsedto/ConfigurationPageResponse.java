package io.github.prottayray.guardian.server.responsedto;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record ConfigurationPageResponse(
        String contractVersion,
        String snapshotId,
        SdkEnvironmentResponse environment,
        @Nullable String audienceId,
        List<FlowVersionConfigurationResponse> items,
        @Nullable String nextCursor) {}
