package io.github.prottayray.guardian.server.responsedto;

import java.util.List;

public record FlowVersionConfigurationResponse(
        long flowVersionId,
        long flowId,
        int version,
        boolean contextPropagationEnabled,
        List<StageConfigurationResponse> stages,
        List<ConnectorConfigurationResponse> connectors) {}
