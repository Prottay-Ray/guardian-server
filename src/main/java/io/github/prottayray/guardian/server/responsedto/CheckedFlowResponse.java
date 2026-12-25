package io.github.prottayray.guardian.server.responsedto;

import java.util.List;

public record CheckedFlowResponse(boolean valid, List<AgentIssueResponse> errors, List<AgentIssueResponse> warnings) {}
