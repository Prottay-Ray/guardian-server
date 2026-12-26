package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ServiceFlowSettingResponse(
        long environmentId,

        @Schema(description = "Empty for the whole environment")
        List<String> audienceIds,

        EnforcementMode enforcementMode,

        @Schema(
                description = "Whether the mode is ENFORCE, but at least one connected instance of the service only "
                        + "monitors the flow, by its own configuration. Also false when nothing is known")
        boolean monitoredByService) {}
