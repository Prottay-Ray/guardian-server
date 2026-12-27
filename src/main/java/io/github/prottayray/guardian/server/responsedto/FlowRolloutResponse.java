package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record FlowRolloutResponse(
        @Schema(
                description =
                        "One entry for each setting: whether its version has started, and otherwise who is missing")
        List<SettingRolloutResponse> settings,

        @Schema(description = "One entry for each setting and each service in its version")
        List<ServiceRolloutResponse> items,

        @Schema(description = "One entry for each setting and each stage of its version, in the order of the flow")
        List<StageActivityResponse> stages) {}
