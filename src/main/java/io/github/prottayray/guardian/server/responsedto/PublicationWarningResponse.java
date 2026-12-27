package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record PublicationWarningResponse(
        @Schema(
                description =
                        "SERVER_STORAGE_MISSING, MONITORED_BY_SERVICE or REQUEST_IN_OTHER_FLOW. Later ones are possible",
                example = "SERVER_STORAGE_MISSING")
        String code,

        String message,
        long serviceId,
        String serviceName,

        @Schema(description = "How many connected instances of the service it is about. 0 when it is about none")
        int instances,

        @Schema(description = "Only for REQUEST_IN_OTHER_FLOW: the stage of the checked version") @Nullable UUID stageKey,

        @Nullable String stageName,

        @Schema(
                description = "Only for REQUEST_IN_OTHER_FLOW: the flow that already checks the request. Null when "
                        + "the caller may not see the service, or when the token of an agent does not cover the flow. Then "
                        + "one warning stands for all of these flows")
        @Nullable OtherFlowResponse otherFlow) {}
