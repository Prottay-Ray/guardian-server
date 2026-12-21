package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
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

    public VersionResponse save(UUID id, SaveRequest request, long userId) {
        EditorSession session = sessionService.requireCurrent(id, request.editRevision(), userId);
        validationService.requireStorable(session.graph());
        FlowVersion version = versionService.persist(session, FlowVersionStatus.DRAFT);
        log.info("User {} saved editing session {} as flow version {}", userId, id, version.getId());
        updateSession(id, () -> sessions.replace(rebase(session, version), session.editRevision()));
        return FlowMapper.toResponse(version);
    }

    public VersionResponse finalizeVersion(UUID id, SaveRequest request, long userId) {
        EditorSession session = sessionService.requireCurrent(id, request.editRevision(), userId);
        validationService.requireFinalizable(session.graph());
        FlowVersion version = versionService.persist(session, FlowVersionStatus.FINALIZED);
        log.info("User {} finalized editing session {} as flow version {}", userId, id, version.getId());
        updateSession(id, () -> sessions.delete(id));
        return FlowMapper.toResponse(version);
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
            log.warn("The version was saved, but editing session {} could not be updated", id, exception);
        }
    }
}
