package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.repository.AuditEventRepository;
import io.github.prottayray.guardian.server.support.IntegrationTest;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.transaction.support.TransactionOperations;

class DatabaseTimeoutTest extends IntegrationTest {

    private static final int USUAL = 5_000;

    @Autowired
    private DataSource pool;

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcOperations jdbc;

    @Autowired
    private TransactionOperations transactions;

    @Autowired
    private AuditEventRepository auditEvents;

    @Test
    void whenMigrationTakesLong_thenItIsNotCutOff() throws SQLException {
        try (Connection usual = pool.getConnection();
                Connection migrating = flyway.getConfiguration().getDataSource().getConnection()) {
            assertThat(usual.getNetworkTimeout()).isEqualTo(USUAL);
            assertThat(migrating.getNetworkTimeout()).isZero();
        }
    }

    @Test
    void whenOldAuditEntriesAreRemoved_thenOnlyThisTransactionMayTakeLonger() {
        Integer duringRemoval = transactions.execute(status -> {
            auditEvents.removeBefore(Instant.EPOCH);
            return timeout();
        });

        assertThat(duringRemoval).isGreaterThan(USUAL);
        assertThat(timeout()).isEqualTo(USUAL);
    }

    private Integer timeout() {
        return jdbc.execute((ConnectionCallback<Integer>) Connection::getNetworkTimeout);
    }
}
