package io.github.prottayray.guardian.server.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;
import org.hibernate.TransactionException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.RedisPipelineException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.UnexpectedRollbackException;

class DataFailuresTest {

    @Test
    void whenConnectionBreaksBeforeTransactionEnds_thenItIsOutageAndNotWhenDatabaseRefusesTheEnd() {
        assertThat(DataFailures.isOutage(new JpaSystemException(new TransactionException(
                        "Unable to rollback against JDBC Connection", new SQLException("Connection is closed")))))
                .isTrue();
        assertThat(DataFailures.isOutage(new JpaSystemException(new TransactionException(
                        "Unable to commit against JDBC Connection", new SQLException("duplicate key", "23505")))))
                .isFalse();
    }

    @Test
    void whenStoreDoesNotAnswer_thenItIsAnOutageWhereverItIsInTheChain() {
        assertThat(List.of(
                        new QueryTimeoutException("Redis command timed out"),
                        new RedisConnectionFailureException("Unable to connect"),
                        new RedisSystemException("Error in execution", new IllegalStateException()),
                        new RedisPipelineException(new IllegalStateException()),
                        new CannotCreateTransactionException("Could not open JPA EntityManager"),
                        new IllegalStateException(new SQLException("terminating connection", "57P01"))))
                .allMatch(DataFailures::isOutage)
                .noneMatch(DataFailures::isConflict);
    }

    @Test
    void whenRequestOrCodeIsWrong_thenItIsNoOutage() {
        IllegalStateException circle = new IllegalStateException();
        circle.initCause(new IllegalStateException(circle));

        assertThat(List.of(
                        new CannotAcquireLockException("deadlock"),
                        new UnexpectedRollbackException("rolled back"),
                        new IllegalStateException(new SQLException("syntax error", "42601")),
                        circle))
                .noneMatch(DataFailures::isOutage);
    }

    @Test
    void whenValueCannotBeStored_thenItIsNoConflict() {
        var failure = new DataIntegrityViolationException("failed", new SQLException("invalid byte", "22021"));

        assertThat(DataFailures.isUnusableValue(failure)).isTrue();
        assertThat(DataFailures.isConflict(failure)).isFalse();
    }

    @Test
    void whenSomebodyWasFaster_thenDescriptionHasNoValues() {
        SQLException cause = new SQLException("Key (email)=(a@guardian.test) already exists", "23505");
        var duplicate = new DataIntegrityViolationException(
                "failed", new ConstraintViolationException("failed", cause, "app_user_email_key"));

        assertThat(DataFailures.describe(duplicate)).isEqualTo("constraint app_user_email_key");
        assertThat(DataFailures.describe(new DataIntegrityViolationException("failed", cause)))
                .isEqualTo("DataIntegrityViolationException");
        assertThat(DataFailures.describe(new ObjectOptimisticLockingFailureException("Flow", 1)))
                .isEqualTo("ObjectOptimisticLockingFailureException");
    }

    @Test
    void whenOutageIsDescribed_thenItIsTheFirstLineOfItsCause() {
        assertThat(DataFailures.describe(new QueryTimeoutException(
                        "Redis command timed out", new IllegalStateException("No answer\nafter 2 seconds"))))
                .isEqualTo("IllegalStateException: No answer");
    }
}
