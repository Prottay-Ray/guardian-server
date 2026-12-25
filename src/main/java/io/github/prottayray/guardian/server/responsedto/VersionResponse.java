package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record VersionResponse(
        long id,
        long flowId,
        int version,
        long revision,
        FlowVersionStatus status,
        boolean contextPropagationEnabled,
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
