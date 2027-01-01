package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.model.AuditFilter;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ReadAuditLogRequest(
        @Nullable List<@NotNull AuditAction> action,
        @Nullable AuditActor actorType,
        @Nullable Long actorId,
        @Nullable Long agentTokenId,
        @Nullable Long affectedUserId,
        @Nullable AuditObject objectType,
        @Nullable Long objectId,
        @Nullable Long environmentId,
        @Nullable Instant from,
        @Nullable Instant to,
        @Nullable String cursor) {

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
