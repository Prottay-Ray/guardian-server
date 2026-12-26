package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ServiceFlowSettingResponse(
        long environmentId,

        @Schema(description = "Empty for the whole environment")
        List<String> audienceIds,

        EnforcementMode enforcementMode) {}
