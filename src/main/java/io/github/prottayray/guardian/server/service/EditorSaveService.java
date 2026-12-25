package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.repository.EditorSessionRepository;
import io.github.prottayray.guardian.server.requestdto.SaveRequest;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorSaveService {

    private final EditorSessionService sessionService;
    private final EditorSessionFactory sessionFactory;
    private final EditorSessionRepository sessions;
    private final EditorVersionService versionService;
    private final FlowValidationService validationService;
    private final VersionResponseAssembler responses;
    private final ExpressionWorkService expressionWork;

    public VersionResponse save(UUID id, SaveRequest request, Caller caller) {
        EditorSession session = sessionService.requireCurrent(id, request.editRevision(), caller);
        validationService.requireStorable(session.graph(), session.flow().projectId());
        FlowVersion version = versionService.persist(session, FlowVersionStatus.DRAFT, caller);
        log.info("User {} saved editing session {} as flow version {}", caller.userId(), id, version.getId());
        updateSession(id, () -> sessions.replace(rebase(session, version), session.editRevision()));
        return responses.toResponse(version);
    }

    public VersionResponse finalizeVersion(UUID id, SaveRequest request, Caller caller) {
        EditorSession session = expressionWork.run(caller, () -> {
            EditorSession current = sessionService.requireCurrent(id, request.editRevision(), caller);
            validationService.requireFinalizable(current.graph(), current.flow().projectId());
            return current;
        });
        FlowVersion version = versionService.persist(session, FlowVersionStatus.FINALIZED, caller);
        log.info("User {} finalized editing session {} as flow version {}", caller.userId(), id, version.getId());
        updateSession(id, () -> sessions.delete(session));
        return responses.toResponse(version);
    }

    private EditorSession rebase(EditorSession session, FlowVersion version) {
        EditedVersion saved = new EditedVersion(version.getId(), version.getRevision(), version.getId());
        return session.savedAs(version.getFlowId(), saved, sessionFactory.nextExpiry());
    }

    // The database already holds the result, and a retry detects it, so a Redis failure must not fail the request.
    private static void updateSession(UUID id, Runnable update) {
        try {
            update.run();
        } catch (DataAccessException exception) {
            log.warn(
                    "The version was saved, but editing session {} could not be updated. {}",
                    id,
                    DataFailures.describe(exception));
        }
    }
}
