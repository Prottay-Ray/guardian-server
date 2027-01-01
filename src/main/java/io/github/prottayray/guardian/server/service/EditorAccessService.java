package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Someone can lose access while an editing session is open, so every use of a session checks it again.
 * The owner keeps a session whose flow was deleted, because it holds the only copy of their work.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EditorAccessService {

    private final FlowRepository flows;
    private final AccessService access;
    private final AccessLevelService accessLevels;

    // The flow can have moved, so the returned session names its current project.
    public EditorSession requireEditable(EditorSession session, Caller caller) {
        if (session.flow().id() == null) {
            access.requireProject(session.flow().projectId(), AccessLevel.EDITOR, caller);
            return session;
        }
        Optional<Flow> flow = flows.findById(session.flow().id());
        flow.ifPresent(row -> access.requireLevel(row, AccessLevel.EDITOR, caller));
        return flow.map(row -> session.inProject(row.getProjectId())).orElse(session);
    }

    public List<EditorSessionSummary> retainEditable(List<EditorSessionSummary> sessions, Caller caller) {
        Map<Long, Flow> flowsById = flows
                .findAllById(sessions.stream()
                        .map(session -> session.flow().id())
                        .filter(id -> id != null)
                        .toList())
                .stream()
                .collect(Collectors.toMap(Flow::getId, Function.identity()));
        Map<Long, AccessLevel> onFlows = accessLevels.onFlows(flowsById.values(), caller);
        Map<Long, AccessLevel> onProjects = accessLevels.onProjects(
                sessions.stream()
                        .filter(session -> session.flow().id() == null)
                        .map(session -> session.flow().projectId())
                        .toList(),
                caller);
        List<EditorSessionSummary> editable = sessions.stream()
                .filter(session -> {
                    Long flowId = session.flow().id();
                    return flowId == null
                            ? isEditor(onProjects.get(session.flow().projectId()))
                            : !flowsById.containsKey(flowId) || isEditor(onFlows.get(flowId));
                })
                .toList();
        log.debug("{} of {} editing sessions can still be used", editable.size(), sessions.size());
        return editable;
    }

    private static boolean isEditor(@Nullable AccessLevel level) {
        return level != null && level.includes(AccessLevel.EDITOR);
    }
}
