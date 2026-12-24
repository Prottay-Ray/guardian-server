package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.responsedto.EditorSessionListResponse;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import io.github.prottayray.guardian.server.responsedto.EditorSessionSummaryResponse;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class EditorSessionMapper {

    private EditorSessionMapper() {}

    public static EditorSessionResponse toResponse(EditorSession session, boolean stale) {
        Optional<EditedVersion> base = Optional.ofNullable(session.base());
        return new EditorSessionResponse(
                session.id(),
                session.flow().projectId(),
                session.flow().id(),
                session.flow().name(),
                session.flow().description(),
                base.map(EditedVersion::id).orElse(null),
                base.map(EditedVersion::revision).orElse(null),
                session.editRevision(),
                stale,
                session.graph(),
                session.createdAt(),
                session.expiresAt());
    }

    public static EditorSessionListResponse toListResponse(List<EditorSessionSummary> sessions, Set<UUID> staleIds) {
        return new EditorSessionListResponse(sessions.stream()
                .map(session -> toResponse(session, staleIds.contains(session.id())))
                .toList());
    }

    private static EditorSessionSummaryResponse toResponse(EditorSessionSummary session, boolean stale) {
        return new EditorSessionSummaryResponse(
                session.id(),
                session.flow().id(),
                session.flow().name(),
                session.base() == null ? null : session.base().id(),
                stale,
                session.hasUnsavedChanges(),
                session.createdAt(),
                session.expiresAt());
    }
}
