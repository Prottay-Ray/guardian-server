package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VersionResponse(
        long id,

        @Schema(
                description =
                        "How SDKs, their logs and runs name this version. Null for a draft, which gets one when it is finalized")
        @Nullable UUID randomId,

        long flowId,
        int version,
        long revision,
        FlowVersionStatus status,
        boolean contextPropagationEnabled,

        @Schema(
                description =
                        "Whether another enforced flow of the same project can allow a request for which this flow "
                                + "has no run")
        boolean sharesRequests,

        @Nullable Long createdBy,
        @Nullable String createdByName,
        @Nullable Long modifiedBy,
        @Nullable String modifiedByName,

        @Schema(description = "The agent that made the last change for modifiedBy. Null when the person did it")
        @Nullable AgentResponse modifiedByAgent,

        @Schema(description = "The last agent that saved this version. Stays when a person saves it afterwards")
        @Nullable AgentResponse lastAgent,

        Instant createdAt,
        Instant modifiedAt) {}
