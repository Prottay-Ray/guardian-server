package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.repository.EditorSessionRepository;
import io.github.prottayray.guardian.server.requestdto.SaveRequest;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.dao.QueryTimeoutException;

class EditorSaveServiceTest {

    private final EditorSessionService current = mock(EditorSessionService.class);
    private final EditorSessionRepository sessions = mock(EditorSessionRepository.class);
    private final EditorVersionService versions = mock(EditorVersionService.class);
    private final VersionResponseAssembler responses = mock(VersionResponseAssembler.class);
    private final EditorSaveService service = new EditorSaveService(
            current,
            mock(EditorSessionFactory.class),
            sessions,
            versions,
            mock(FlowValidationService.class),
            responses,
            new ExpressionWorkService());

    // The version is in PostgreSQL by then, so an error would say something wrong.
    @Test
    void whenRedisFailsAfterTheVersionIsStored_thenPersonStillGetsIt() {
        EditorSession session = mock(EditorSession.class, Answers.RETURNS_DEEP_STUBS);
        FlowVersion version = mock(FlowVersion.class);
        VersionResponse response = mock(VersionResponse.class);
        when(current.requireCurrent(any(), anyLong(), any())).thenReturn(session);
        when(versions.persist(any(), any(), any())).thenReturn(version);
        when(responses.toResponse(version)).thenReturn(response);
        doThrow(new QueryTimeoutException("Redis command timed out"))
                .when(sessions)
                .delete(session);
        when(sessions.replace(any(), anyLong())).thenThrow(new QueryTimeoutException("Redis command timed out"));
        Caller caller = new Caller(1, 0, true, null);

        assertThat(service.save(UUID.randomUUID(), new SaveRequest(1L), caller)).isSameAs(response);
        assertThat(service.finalizeVersion(UUID.randomUUID(), new SaveRequest(1L), caller))
                .isSameAs(response);
    }
}
