package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record HealthProblemResponse(
        @Schema(description = "The same codes as in the rollout of the flow", example = "STAGE_UNHANDLED")
        String code,

        @Schema(description = "How many stages have it. 0 when it is about the whole version")
        int stages,

        @Schema(
                description =
                        "How many connected instances say so. When it differs between the stages of a service, the "
                                + "largest number")
        int instances) {}
