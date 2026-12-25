package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.enums.SystemPart;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// An entry of the audit log with the names that things have today. Something that was deleted keeps its last one.
public record AuditEvent(
        long id,
        Instant at,
        AuditAction action,
        AuditActor actorType,
        @Nullable SystemPart systemPart,
        @Nullable Long actorId,
        @Nullable String actorName,
        @Nullable Long agentTokenId,
        @Nullable String agentName,
        @Nullable String address,
        @Nullable String requestId,
        AuditObject objectType,
        @Nullable Long objectId,
        @Nullable String objectName,
        boolean objectDeleted,
        @Nullable Long affectedUserId,
        @Nullable String affectedUserName,
        @Nullable Long environmentId,
        @Nullable String environmentName,
        List<AuditChange> changes,
        @Nullable Long publicationId) {}
