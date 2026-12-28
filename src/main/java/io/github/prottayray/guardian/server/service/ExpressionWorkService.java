package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/*
 * Compiling and evaluating the expressions of a large flow can keep a processor busy for a second. So only a few calls
 * do it at once, and the others wait for a moment or are refused. What SDKs ask for needs none of this and never waits.
 */
@Slf4j
@Service
public class ExpressionWorkService {

    // The console checks a flow and tries it at the same time.
    private static final int CALLS_PER_PERSON = 4;
    private static final int WAITING_CALLS = 20;
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(2);

    private final Semaphore slots;
    private final Duration longestWait;
    private final Map<Long, Integer> callsByPerson = new ConcurrentHashMap<>();
    private final ThreadLocal<Boolean> entered = ThreadLocal.withInitial(() -> false);
    private final ThreadLocal<Boolean> running = ThreadLocal.withInitial(() -> false);

    @Autowired
    public ExpressionWorkService() {
        // Half of the processors stay free for everything else.
        this(Math.max(1, Runtime.getRuntime().availableProcessors() / 2), LONGEST_WAIT);
    }

    public ExpressionWorkService(int slots, Duration longestWait) {
        this.slots = new Semaphore(slots, true);
        this.longestWait = longestWait;
    }

    // An agent counts as the person it works for.
    public <T> T run(Caller caller, Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Waiting here would keep a database connection");
        }
        if (entered.get()) {
            return runInSlot(work);
        }
        enter(caller);
        try {
            return runInSlot(work);
        } finally {
            leave(caller);
        }
    }

    /*
     * Takes one of the places of the person for this thread, until it leaves. Everything that follows a refusal is
     * saved.
     */
    public void enter(Caller caller) {
        if (callsByPerson.merge(caller.userId(), 1, Integer::sum) > CALLS_PER_PERSON) {
            giveBack(caller);
            throw busy("Guardian is still checking other flows for you. Try again in a moment");
        }
        entered.set(true);
    }

    public void leave(Caller caller) {
        entered.remove();
        giveBack(caller);
    }

    // Whatever checks a whole flow asks this, so that a new way to do it cannot go around the limit.
    public void requireRunning() {
        if (!running.get()) {
            throw new IllegalStateException("Expressions of a whole flow are only checked inside of run()");
        }
    }

    private <T> T runInSlot(Supplier<T> work) {
        if (slots.getQueueLength() >= WAITING_CALLS || !acquireSlot()) {
            throw busy("Guardian is still checking other flows. Try again in a moment");
        }
        running.set(true);
        try {
            return work.get();
        } finally {
            running.remove();
            slots.release();
        }
    }

    // Restoring the interruption needs the thread, and starts none.
    @SuppressWarnings("PMD.DoNotUseThreads")
    private boolean acquireSlot() {
        try {
            return slots.tryAcquire(longestWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Stopped waiting, because the server shuts down");
            return false;
        }
    }

    private void giveBack(Caller caller) {
        callsByPerson.computeIfPresent(caller.userId(), (id, calls) -> calls == 1 ? null : calls - 1);
    }

    private static ApiException busy(String message) {
        return new ApiException(ErrorCode.SERVER_BUSY, message);
    }
}
