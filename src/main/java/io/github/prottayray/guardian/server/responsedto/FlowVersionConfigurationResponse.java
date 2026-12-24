package io.github.prottayray.guardian.server.responsedto;

import java.util.List;

public record FlowVersionConfigurationResponse(
        long flowVersionId,
        int version,
        FlowSummaryResponse flow,
        boolean contextPropagationEnabled,
        List<StageConfigurationResponse> stages,
        List<ConnectorConfigurationResponse> connectors) {}
