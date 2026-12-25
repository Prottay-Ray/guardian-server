package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.mapper.EditorSessionMapper;
import io.github.prottayray.guardian.server.mapper.ValidationReportMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.repository.EditorSessionRepository;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.ReplaceGraphRequest;
import io.github.prottayray.guardian.server.responsedto.EditorSessionListResponse;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import io.github.prottayray.guardian.server.responsedto.ValidationReportResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorSessionService {

    private final EditorSessionRepository sessions;
    private final EditorSessionFactory sessionFactory;
    private final EditorAccessService editorAccess;
    private final EditorStalenessService stalenessService;
    private final FlowValidationService validationService;
    private final ExpressionWorkService expressionWork;

    public EditorSessionResponse open(OpenSessionRequest request, Caller caller) {
        caller.requirePerson();
        EditorSession session = sessionFactory.create(request, caller);
        sessions.create(session);
        log.info("User {} opened editing session {} for flow {}", caller.userId(), session.id(), request.flowId());
        return EditorSessionMapper.toResponse(session, false);
    }

    public EditorSessionListResponse list(Caller caller) {
        caller.requirePerson();
        List<EditorSessionSummary> own = editorAccess.retainEditable(sessions.findByOwner(caller.userId()), caller);
        return EditorSessionMapper.toListResponse(own, stalenessService.findStale(own));
    }

    public EditorSessionResponse get(UUID id, Caller caller) {
        EditorSession session = requireEditable(id, caller);
        return EditorSessionMapper.toResponse(session, stalenessService.isStale(session));
    }

    public EditorSessionResponse replaceGraph(UUID id, ReplaceGraphRequest request, Caller caller) {
        EditorSession session = requireCurrent(id, request.editRevision(), caller);
        if (request.graph().hasDuplicateStageKeys()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Stage keys must be unique");
        }
        EditorSession updated =
                session.withGraph(request.graph().withoutDanglingConnectors(), sessionFactory.nextExpiry());
        if (!sessions.replace(updated, session.editRevision())) {
            throw changedElsewhere();
        }
        log.debug("Editing session {} is now at revision {}", id, updated.editRevision());
        return EditorSessionMapper.toResponse(updated, stalenessService.isStale(updated));
    }

    public ValidationReportResponse validate(UUID id, Caller caller) {
        // A graph can be large, so it is only loaded when it is its turn.
        return expressionWork.run(caller, () -> {
            EditorSession session = requireEditable(id, caller);
            return ValidationReportMapper.toResponse(
                    validationService.validate(session.graph(), session.flow().projectId()));
        });
    }

    public void discard(UUID id, Caller caller) {
        sessions.delete(requireOwned(id, caller));
        log.info("User {} discarded editing session {}", caller.userId(), id);
    }

    public EditorSession requireCurrent(UUID id, long editRevision, Caller caller) {
        EditorSession session = requireEditable(id, caller);
        if (session.editRevision() != editRevision) {
            throw changedElsewhere();
        }
        return session;
    }

    public EditorSession requireEditable(UUID id, Caller caller) {
        return editorAccess.requireEditable(requireOwned(id, caller), caller);
    }

    // An agent saves its work at once, so it never touches the unsaved work of the person.
    private EditorSession requireOwned(UUID id, Caller caller) {
        caller.requirePerson();
        return sessions.find(id)
                .filter(session -> session.ownerId() == caller.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Editing session"));
    }

    private static StaleEditException changedElsewhere() {
        return new StaleEditException("The working copy was changed by another request");
    }
}
