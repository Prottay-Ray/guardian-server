package io.github.prottayray.guardian.server.responsedto;

import java.util.List;

public record PublishedFlowResponse(FlowResponse flow, List<PublicationWarningResponse> warnings, String consoleUrl) {}
