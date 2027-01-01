package io.github.prottayray.guardian.server.model;

import java.util.UUID;
import java.util.stream.Stream;

// Before the first save, a session has neither a flow nor a base.
public record SavedEditorSession(UUID id, long flowId, EditedVersion base) {

    public static Stream<SavedEditorSession> of(EditorSessionSummary session) {
        Long flowId = session.flow().id();
        EditedVersion base = session.base();
        return flowId == null || base == null
                ? Stream.empty()
                : Stream.of(new SavedEditorSession(session.id(), flowId, base));
    }
}
