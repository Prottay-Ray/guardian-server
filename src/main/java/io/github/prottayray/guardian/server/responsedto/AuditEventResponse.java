package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

@Schema(description = "Names are those of today. Something that was deleted keeps its last name")
public record AuditEventResponse(
        long id,
        Instant at,
        AuditAction action,

        @Schema(description = "AGENT is a coding agent that acted with the rights of the actor")
        AuditActor actorType,

        @Nullable Long actorId,
        @Nullable String actorName,

        @Schema(description = "The token of the agent. Null for everyone else") @Nullable Long agentTokenId,

        @Schema(description = "The name that the actor gave the agent") @Nullable String agentName,

        @Nullable String address,

        @Schema(description = "Finds the lines of this request in the log of the server") @Nullable String requestId,

        AuditObject objectType,
        @Nullable Long objectId,
        @Nullable String objectName,

        @Schema(description = "Whose account or access changed") @Nullable Long affectedUserId,

        @Nullable String affectedUserName,
        @Nullable Long environmentId,
        @Nullable String environmentName,

        @Schema(
                description =
                        "The number of the version of the flow, for entries about versions and settings. A setting has it after the change, and one that was removed had it before")
        @Nullable Integer version,

        @Schema(description = "Without values for descriptions and names of people")
        List<AuditChange> changes,

        @Schema(description = "The entry in the history of the flow") @Nullable Long publicationId) {}
