package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.model.AuditChange;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditEvent;
import io.github.prottayray.guardian.server.model.AuditLine;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class AuditEventMapper {

    private static final String VERSION = "version";

    private AuditEventMapper() {}

    // The history of publications has the IDs of versions, and people only know their numbers.
    public static AuditEventResponse toResponse(
            AuditEvent event, @Nullable FlowPublication publication, Map<Long, Integer> versionNumbers) {
        List<AuditChange> changes = changesOf(event.changes(), publication, versionNumbers);
        return new AuditEventResponse(
                event.id(),
                event.at(),
                event.action(),
                event.actorType(),
                event.systemPart(),
                event.actorId(),
                event.actorName(),
                event.agentTokenId(),
                event.agentName(),
                event.address(),
                event.requestId(),
                event.objectType(),
                event.objectId(),
                event.objectName(),
                event.objectDeleted(),
                event.affectedUserId(),
                event.affectedUserName(),
                event.environmentId(),
                event.environmentName(),
                versionOf(changes, publication, versionNumbers),
                changes,
                event.publicationId());
    }

    public static AuditLine toLine(
            AuditEntry.Stored stored,
            AuditEntry entry,
            AuditOrigin origin,
            @Nullable FlowPublication publication,
            Map<Long, Integer> versionNumbers) {
        List<AuditChange> changes = changesOf(entry.changes(), publication, versionNumbers);
        return new AuditLine(
                stored.id(),
                stored.at(),
                entry.action(),
                origin.actor(),
                origin.systemPart(),
                origin.actorId(),
                origin.agentTokenId(),
                origin.address(),
                origin.requestId(),
                entry.action().getObject(),
                entry.objectId(),
                entry.affectedUserId(),
                entry.environmentId(),
                publication == null ? null : publication.getSettingId(),
                versionOf(changes, publication, versionNumbers),
                entry.publicationId(),
                changes);
    }

    private static List<AuditChange> changesOf(
            List<AuditChange> own, @Nullable FlowPublication publication, Map<Long, Integer> versionNumbers) {
        return publication == null
                ? own
                : AuditChange.between(
                        describe(publication.getPreviousState(), versionNumbers),
                        describe(publication.getNewState(), versionNumbers));
    }

    // A change of a setting does not name the version when that stays the same.
    private static @Nullable Integer versionOf(
            List<AuditChange> changes, @Nullable FlowPublication publication, Map<Long, Integer> versionNumbers) {
        if (publication != null) {
            PublicationState state =
                    Objects.requireNonNullElse(publication.getNewState(), publication.getPreviousState());
            return versionNumbers.get(state.flowVersionId());
        }
        return changes.stream()
                .filter(change -> VERSION.equals(change.field()))
                .map(change -> Integer.valueOf(Objects.requireNonNullElse(change.after(), change.before())))
                .findFirst()
                .orElse(null);
    }

    private static Map<String, String> describe(@Nullable PublicationState state, Map<Long, Integer> versionNumbers) {
        return state == null
                ? Map.of()
                : AuditMapper.toMap(
                        VERSION,
                        versionNumbers.get(state.flowVersionId()),
                        "versionId",
                        state.flowVersionId(),
                        "audienceIds",
                        String.join(", ", state.audienceIds()),
                        "enforcementMode",
                        state.enforcementMode(),
                        "enabled",
                        state.enabled());
    }
}
