package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    // Loads the versions of all sessions together, so the number of queries does not grow with the list.
    public Set<UUID> findStale(Collection<EditorSessionSummary> sessions) {
        List<EditorSessionSummary> saved =
                sessions.stream().filter(session -> session.base() != null).toList();
        if (saved.isEmpty()) {
            return Set.of();
        }
        Map<UUID, FlowVersion> written = index(
                versions.findBySavedBySessionIdIn(collect(saved, EditorSessionSummary::id)),
                FlowVersion::getSavedBySessionId);
        Map<Long, FlowVersion> newest = index(
                versions.findNewest(collect(saved, session -> session.flow().id())), FlowVersion::getFlowId);
        Map<Long, FlowVersion> current = index(
                versions.findAllById(collect(saved, session -> session.base().id())), FlowVersion::getId);
        Set<UUID> stale = saved.stream()
                .filter(session -> isStale(
                        session.base(),
                        current.get(session.base().id()),
                        newest.get(session.flow().id()),
                        written.get(session.id())))
                .map(EditorSessionSummary::id)
                .collect(Collectors.toSet());
        log.debug("{} of {} editing sessions are stale", stale.size(), sessions.size());
        return stale;
    }

    // A version written by the session itself is current even if Redis missed that save.
    private static boolean isStale(EditedVersion base, FlowVersion current, FlowVersion newest, FlowVersion written) {
        boolean newestIsKnown = newest != null
                && (newest.getId() == base.latestVersionId()
                        || written != null && newest.getId().equals(written.getId()));
        return !newestIsKnown || written == null && hasChanged(base, current);
    }

    private static boolean hasChanged(EditedVersion base, FlowVersion current) {
        return current == null || current.getRevision() != base.revision();
    }

    private static <K> Set<K> collect(List<EditorSessionSummary> sessions, Function<EditorSessionSummary, K> key) {
        return sessions.stream().map(key).collect(Collectors.toSet());
    }

    private static <K> Map<K, FlowVersion> index(List<FlowVersion> rows, Function<FlowVersion, K> key) {
        return rows.stream().collect(Collectors.toMap(key, Function.identity()));
    }
}
