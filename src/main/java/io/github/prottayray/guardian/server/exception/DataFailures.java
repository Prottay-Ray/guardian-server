package io.github.prottayray.guardian.server.exception;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.hibernate.TransactionException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.RedisPipelineException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionTimedOutException;

/*
 * Tells what a failure of PostgreSQL or Redis means, and describes it in one line. Many requests fail at once when one
 * of them is down, and a stack trace for each would hide everything else in the log.
 */
public final class DataFailures {

    private static final List<Class<? extends Exception>> OUTAGES = List.of(
            DataAccessResourceFailureException.class,
            RecoverableDataAccessException.class,
            TransientDataAccessException.class,
            RedisSystemException.class,
            RedisPipelineException.class,
            CannotCreateTransactionException.class,
            TransactionTimedOutException.class);
    // The connection, the resources and the operators of PostgreSQL.
    private static final Set<String> OUTAGE_STATES = Set.of("08", "53", "57");
    // Such as a text with the character 0, which PostgreSQL cannot store.
    private static final String UNUSABLE_VALUE_STATE = "22";
    private static final int STATE_CLASS_LENGTH = 2;
    // Causes can form a circle.
    private static final int MOST_CAUSES = 20;

    private DataFailures() {}

    // The data store did not answer, so the same request can work later.
    public static boolean isOutage(Throwable failure) {
        return hasCause(failure, DataFailures::saysOutage);
    }

    // Somebody else was faster.
    public static boolean isConflict(Throwable failure) {
        return failure instanceof ConcurrencyFailureException
                || failure instanceof DataIntegrityViolationException && !isUnusableValue(failure);
    }

    public static boolean isUnusableValue(Throwable failure) {
        return hasCause(failure, cause -> stateClass(cause).equals(Optional.of(UNUSABLE_VALUE_STATE)));
    }

    // The message of the database is left out for a conflict, because it repeats values such as an email address.
    public static String describe(Throwable failure) {
        if (isConflict(failure)) {
            return causes(failure)
                    .filter(ConstraintViolationException.class::isInstance)
                    .map(cause -> "constraint " + ((ConstraintViolationException) cause).getConstraintName())
                    .findFirst()
                    .orElse(failure.getClass().getSimpleName());
        }
        Throwable root = causes(failure).reduce(failure, (outer, inner) -> inner);
        String message = String.valueOf(root.getMessage()).lines().findFirst().orElse("");
        return root.getClass().getSimpleName() + ": " + message;
    }

    private static boolean saysOutage(Throwable cause) {
        return !(cause instanceof ConcurrencyFailureException)
                        && OUTAGES.stream().anyMatch(type -> type.isInstance(cause))
                || stateClass(cause).filter(OUTAGE_STATES::contains).isPresent()
                || lostConnectionAtEnd(cause);
    }

    // The pool closes a broken connection. Ending its transaction then fails without a state.
    private static boolean lostConnectionAtEnd(Throwable cause) {
        return cause instanceof TransactionException
                && cause.getCause() instanceof SQLException exception
                && exception.getSQLState() == null;
    }

    private static Optional<String> stateClass(Throwable cause) {
        return cause instanceof SQLException exception
                ? Optional.ofNullable(exception.getSQLState())
                        .filter(state -> state.length() > STATE_CLASS_LENGTH)
                        .map(state -> state.substring(0, STATE_CLASS_LENGTH))
                : Optional.empty();
    }

    private static boolean hasCause(Throwable failure, Predicate<Throwable> condition) {
        return causes(failure).anyMatch(condition);
    }

    private static Stream<Throwable> causes(Throwable failure) {
        return Stream.<Throwable>iterate(failure, cause -> cause != null, Throwable::getCause)
                .limit(MOST_CAUSES);
    }
}
