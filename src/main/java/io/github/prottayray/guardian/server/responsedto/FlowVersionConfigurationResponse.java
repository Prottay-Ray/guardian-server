package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record FlowVersionConfigurationResponse(
        @Schema(description = "Random, and never used for another version")
        UUID flowVersionId,

        long flowId,
        int version,

        @Schema(
                description =
                        "Names of the rules that an SDK has to know to check this version. An SDK that does not know one "
                                + "cannot use the version")
        List<String> requires,

        boolean contextPropagationEnabled,

        @Schema(
                description =
                        "Whether another enforced flow of the same project can allow a request for which this flow "
                                + "has no run")
        boolean sharesRequests,

        List<StageConfigurationResponse> stages,
        List<ConnectorConfigurationResponse> connectors) {}
