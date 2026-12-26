package io.github.prottayray.guardian.server.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.enums.AuditObject;
import io.github.prottayray.guardian.server.enums.SystemPart;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

// An entry of the audit log as a line in the log of the server. Others search in it, so the names never change.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditLine(
        long id,
        Instant at,
        AuditAction action,
        AuditActor actorType,
        @Nullable SystemPart systemPart,
        @Nullable Long actorId,
        @Nullable Long agentTokenId,
        @Nullable String address,
        @Nullable String requestId,
        AuditObject objectType,
        @Nullable Long objectId,
        @Nullable Long affectedUserId,
        @Nullable Long environmentId,
        @Nullable Long settingId,
        @Nullable Integer version,
        @Nullable Long publicationId,
        List<AuditChange> changes) {}
