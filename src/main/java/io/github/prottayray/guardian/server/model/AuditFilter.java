package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record AuditFilter(
        List<AuditAction> actions,
        @Nullable AuditActor actorType,
        @Nullable Long actorId,
        @Nullable Long agentTokenId,
        @Nullable Long affectedUserId,
        @Nullable AuditObject objectType,
        @Nullable Long objectId,
        @Nullable Long environmentId,
        @Nullable Instant from,
        @Nullable Instant to,
        @Nullable FlowSelection selection) {

    // Only entries about these projects and flows. Null for all.
    public AuditFilter limitedTo(@Nullable FlowSelection chosen) {
        return new AuditFilter(
                actions,
                actorType,
                actorId,
                agentTokenId,
                affectedUserId,
                objectType,
                objectId,
                environmentId,
                from,
                to,
                chosen);
    }
}
