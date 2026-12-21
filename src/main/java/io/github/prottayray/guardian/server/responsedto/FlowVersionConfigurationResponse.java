package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;

public record FlowVersionConfigurationResponse(
        long flowVersionId,
        int version,
        FlowSummaryResponse flow,
        boolean contextPropagationEnabled,
        EnforcementMode enforcementMode,
        List<StageConfigurationResponse> stages,
        List<ConnectorConfigurationResponse> connectors) {}
