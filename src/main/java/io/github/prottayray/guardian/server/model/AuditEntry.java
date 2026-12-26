package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditObject;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// What happened to which object.
public record AuditEntry(
        AuditAction action,
        @Nullable Long objectId,
        @Nullable Long affectedUserId,
        @Nullable Long environmentId,
        List<AuditChange> changes,
        @Nullable Long publicationId) {

    // What the database adds.
    public record Stored(long id, Instant at) {}

    public static AuditEntry of(AuditAction action, @Nullable Long objectId) {
        Long affectedUserId = action.getObject() == AuditObject.USER ? objectId : null;
        return new AuditEntry(action, objectId, affectedUserId, null, List.of(), null);
    }

    public AuditEntry affecting(long userId) {
        return new AuditEntry(action, objectId, userId, environmentId, changes, publicationId);
    }

    public AuditEntry inEnvironment(long id) {
        return new AuditEntry(action, objectId, affectedUserId, id, changes, publicationId);
    }

    public AuditEntry withPublication(long id) {
        return new AuditEntry(action, objectId, affectedUserId, environmentId, changes, id);
    }

    public AuditEntry changing(Map<String, String> before, Map<String, String> after) {
        return new AuditEntry(
                action, objectId, affectedUserId, environmentId, AuditChange.between(before, after), publicationId);
    }

    public AuditEntry changing(String field, @Nullable Object before, @Nullable Object after) {
        return changing(toMap(field, before), toMap(field, after));
    }

    private static Map<String, String> toMap(String field, @Nullable Object value) {
        return value == null ? Map.of() : Map.of(field, value.toString());
    }
}
