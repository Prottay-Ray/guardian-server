package io.github.prottayray.guardian.server.responsedto;

import java.util.List;

public record ConfigurationPageResponse(
        String contractVersion, String snapshotId, List<FlowVersionConfigurationResponse> items, String nextCursor) {}
