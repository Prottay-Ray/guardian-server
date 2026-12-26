package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.AuditActor;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.properties.AuditProperties;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class AuditLineServiceTest {

    private static final String LOGGER = "guardian.audit";
    private static final String FORGED =
            "x\"}\n2026-01-01T00:00:00Z  INFO 1 --- [a] guardian.audit : {\"action\":\"CREDENTIAL_REVOKED\"}\r\u2028\u0085\u001b[2J";

    @BeforeEach
    void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void endTransaction() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void whenValueLooksLikeAnotherEntry_thenItStaysInsideOfItsLine(CapturedOutput output) {
        write(true);
        assertThat(output).doesNotContain(LOGGER);

        commit();

        assertThat(output.getAll().lines().filter(line -> line.contains(LOGGER)))
                .singleElement()
                .satisfies(line -> assertThat(line).contains("\\n2026-01-01", "\\u2028", "\\u0085", "\\u001B[2J"));
        assertThat(output).doesNotContain("\"action\":\"CREDENTIAL_REVOKED\"");
    }

    @Test
    void whenItIsSwitchedOff_thenThereIsNoLine(CapturedOutput output) {
        write(false);
        commit();

        assertThat(output).doesNotContain(LOGGER);
    }

    private static void write(boolean isOn) {
        AuditLineService lines = new AuditLineService(
                new AuditProperties(Duration.ofDays(365), isOn), mock(FlowVersionRepository.class), new JsonMapper());
        lines.writeAfterCommit(
                new AuditEntry.Stored(1, Instant.EPOCH),
                AuditEntry.of(AuditAction.PROJECT_UPDATED, 1L).changing("name", "Old", FORGED),
                new AuditOrigin(AuditActor.PERSON, null, 1L, null, "10.0.0.7", "request-1"),
                null);
    }

    private static void commit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
    }
}
