package io.github.prottayray.guardian.server.responsedto;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record FoundFlowsResponse(
        List<ProjectResponse> projects,
        List<EnvironmentResponse> environments,
        List<FlowResponse> flows,
        @Nullable String nextCursor) {}
