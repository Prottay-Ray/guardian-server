package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.model.SavedEditorSession;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EditorStalenessService {

    private final FlowVersionRepository versions;

    public boolean isStale(EditorSession session) {
        return !findStale(List.of(session.summary())).isEmpty();
    }

    public Set<UUID> findStale(Collection<EditorSessionSummary> sessions) {
        List<SavedEditorSession> saved =
                sessions.stream().flatMap(SavedEditorSession::of).toList();
        if (saved.isEmpty()) {
            return Set.of();
        }
        Map<UUID, FlowVersion> written = index(
                versions.findBySavedBySessionIdIn(collect(saved, SavedEditorSession::id)),
                version -> Objects.requireNonNull(version.getSavedBySessionId()));
        Map<Long, FlowVersion> newest =
                index(versions.findNewest(collect(saved, SavedEditorSession::flowId)), FlowVersion::getFlowId);
        Map<Long, FlowVersion> current = index(
                versions.findAllById(collect(saved, session -> session.base().id())), FlowVersion::getId);
        Set<UUID> stale = saved.stream()
                .filter(session -> isStale(
                        session.base(),
                        current.get(session.base().id()),
                        newest.get(session.flowId()),
                        written.get(session.id())))
                .map(SavedEditorSession::id)
                .collect(Collectors.toSet());
        log.debug("{} of {} editing sessions are stale", stale.size(), sessions.size());
        return stale;
    }

    // A version written by the session itself is current even if Redis missed that save.
    private static boolean isStale(
            EditedVersion base,
            @Nullable FlowVersion current,
            @Nullable FlowVersion newest,
            @Nullable FlowVersion written) {
        boolean newestIsKnown = newest != null
                && (newest.getId() == base.latestVersionId()
                        || written != null && newest.getId().equals(written.getId()));
        return !newestIsKnown || written == null && hasChanged(base, current);
    }

    private static boolean hasChanged(EditedVersion base, @Nullable FlowVersion current) {
        return current == null || current.getRevision() != base.revision();
    }

    private static <K> Set<K> collect(List<SavedEditorSession> sessions, Function<SavedEditorSession, K> key) {
        return sessions.stream().map(key).collect(Collectors.toSet());
    }

    private static <K> Map<K, FlowVersion> index(List<FlowVersion> rows, Function<FlowVersion, K> key) {
        return rows.stream().collect(Collectors.toMap(key, Function.identity()));
    }
}
