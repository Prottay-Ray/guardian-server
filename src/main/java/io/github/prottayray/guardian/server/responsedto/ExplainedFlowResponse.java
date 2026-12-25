package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.AgentGraph;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public record ExplainedFlowResponse(
        FlowResponse flow,
        VersionResponse version,
        AgentGraph graph,
        CheckedFlowResponse validation,
        @Nullable VersionDiffResponse changesSinceComparedVersion,
        List<VersionResponse> latestVersions,
        List<PublicationResponse> latestPublications,
        Map<Long, List<ServiceRolloutResponse>> instancesByEnvironmentId,
        String consoleUrl) {}
