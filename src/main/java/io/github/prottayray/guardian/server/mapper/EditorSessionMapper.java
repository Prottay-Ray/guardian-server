package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import java.util.Optional;

public final class EditorSessionMapper {

    private EditorSessionMapper() {}

    public static EditorSessionResponse toResponse(EditorSession session, boolean stale) {
        Optional<EditedVersion> base = Optional.ofNullable(session.base());
        return new EditorSessionResponse(
                session.id(),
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
}
