package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.mapper.EditorSessionMapper;
import io.github.prottayray.guardian.server.mapper.ValidationReportMapper;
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
    private final EditorStalenessService stalenessService;
    private final FlowValidationService validationService;

    public EditorSessionResponse open(OpenSessionRequest request, long userId) {
        EditorSession session = sessionFactory.create(request, userId);
        sessions.create(session);
        log.info("User {} opened editing session {} for flow {}", userId, session.id(), request.flowId());
        return EditorSessionMapper.toResponse(session, false);
    }

    public EditorSessionListResponse list(long userId) {
        List<EditorSessionSummary> own = sessions.findByOwner(userId);
        return EditorSessionMapper.toListResponse(own, stalenessService.findStale(own));
    }

    public EditorSessionResponse get(UUID id, long userId) {
        EditorSession session = requireOwned(id, userId);
        return EditorSessionMapper.toResponse(session, stalenessService.isStale(session));
    }

    public EditorSessionResponse replaceGraph(UUID id, ReplaceGraphRequest request, long userId) {
        EditorSession session = requireCurrent(id, request.editRevision(), userId);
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

    public ValidationReportResponse validate(UUID id, long userId) {
        EditorSession session = requireOwned(id, userId);
        return ValidationReportMapper.toResponse(validationService.validate(session.graph()));
    }

    public void discard(UUID id, long userId) {
        sessions.delete(requireOwned(id, userId));
        log.info("User {} discarded editing session {}", userId, id);
    }

    public EditorSession requireCurrent(UUID id, long editRevision, long userId) {
        EditorSession session = requireOwned(id, userId);
        if (session.editRevision() != editRevision) {
            throw changedElsewhere();
        }
        return session;
    }

    private EditorSession requireOwned(UUID id, long userId) {
        return sessions.find(id)
                .filter(session -> session.ownerId() == userId)
                .orElseThrow(() -> new ResourceNotFoundException("Editing session"));
    }

    private static StaleEditException changedElsewhere() {
        return new StaleEditException("The working copy was changed by another request");
    }
}
