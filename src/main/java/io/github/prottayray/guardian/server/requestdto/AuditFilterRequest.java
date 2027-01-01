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
import org.jspecify.annotations.Nullable;

public record AuditFilterRequest(
        @Nullable List<@NotNull AuditAction> action,
        @Nullable AuditActor actorType,

        @Schema(description = "Who did it") @Nullable Long actorId,

        @Schema(description = "What the agent with this token did") @Nullable Long agentTokenId,

        @Schema(description = "Whose account or access changed") @Nullable Long affectedUserId,

        @Nullable AuditObject objectType,

        @Schema(description = "Use it together with objectType") @Nullable Long objectId,

        @Nullable Long environmentId,

        @Schema(description = "From this time on") @Nullable Instant from,

        @Schema(description = "Before this time") @Nullable Instant to) {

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
