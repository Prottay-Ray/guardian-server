package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.model.AuditFilter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record AuditFilterRequest(
        List<@NotNull AuditAction> action,
        AuditActor actorType,

        @Schema(description = "Who did it") Long actorId,

        @Schema(description = "What the agent with this token did")
        Long agentTokenId,

        @Schema(description = "Whose account or access changed")
        Long affectedUserId,

        AuditObject objectType,

        @Schema(description = "Use it together with objectType")
        Long objectId,

        Long environmentId,

        @Schema(description = "From this time on") Instant from,

        @Schema(description = "Before this time") Instant to) {

    public AuditFilter toFilter() {
        return new AuditFilter(
                Objects.requireNonNullElse(action, List.of()),
                actorType,
                actorId,
                agentTokenId,
                affectedUserId,
                objectType,
                objectId,
                environmentId,
                from,
                to,
                null);
    }
}
