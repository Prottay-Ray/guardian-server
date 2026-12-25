package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Timeout(30)
class ExpressionWorkServiceTest {

    private static final Duration LONG = Duration.ofSeconds(20);

    private final ExecutorService threads = Executors.newCachedThreadPool();
    private final CountDownLatch finish = new CountDownLatch(1);

    @AfterEach
    void stop() {
        finish.countDown();
        threads.shutdownNow();
    }

    @Test
    void whenPersonHasFourCalls_thenOnlyThisPersonIsRefused() throws InterruptedException {
        ExpressionWorkService service = new ExpressionWorkService(5, LONG);
        start(service, 1, 4);

        assertBusy(() -> service.run(caller(1), () -> "done"));
        assertThat(service.run(caller(2), () -> "done")).isEqualTo("done");
    }

    @Test
    void whenManyCallsComeAtOnce_thenAllAnswerAndNoMoreThanTheSlotsRunTogether() {
        ExpressionWorkService service = new ExpressionWorkService(2, LONG);
        AtomicInteger together = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        List<CompletableFuture<Integer>> calls = new ArrayList<>();
        for (int person = 0; person < 15; person++) {
            Caller caller = caller(person);
            calls.add(CompletableFuture.supplyAsync(
                    () -> service.run(caller, () -> {
                        most.accumulateAndGet(together.incrementAndGet(), Math::max);
                        pause();
                        return together.decrementAndGet();
                    }),
                    threads));
        }
        calls.forEach(CompletableFuture::join);

        assertThat(most).hasValue(2);
    }

    @Test
    void whenTooManyCallsWait_thenNextIsRefusedAtOnce() {
        ExpressionWorkService service = new ExpressionWorkService(1, LONG);
        List<CompletableFuture<Void>> calls = new ArrayList<>();
        for (int person = 0; person < 40; person++) {
            Caller caller = caller(person);
            calls.add(CompletableFuture.runAsync(() -> service.run(caller, this::waitForEnd), threads));
        }

        // The number of those waiting is an estimate while others arrive.
        assertThatThrownBy(() -> CompletableFuture.anyOf(calls.toArray(CompletableFuture[]::new))
                        .join())
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(ApiException.class);
    }

    @Test
    void whenNoSlotGetsFree_thenCallIsRefusedAndTheNextOneWorksAgain() throws InterruptedException {
        ExpressionWorkService service = new ExpressionWorkService(1, Duration.ofMillis(20));
        CompletableFuture<Void> first = start(service, 1, 1);
        for (int call = 0; call < 10; call++) {
            assertBusy(() -> service.run(caller(2), () -> "done"));
        }

        finish.countDown();
        first.join();
        assertThat(service.run(caller(2), () -> "done")).isEqualTo("done");
    }

    @Test
    void whenWorkFails_thenItsSlotIsFreeAgain() {
        ExpressionWorkService service = new ExpressionWorkService(1, Duration.ZERO);
        for (int call = 0; call < 10; call++) {
            assertThatThrownBy(() -> service.run(caller(1), () -> {
                        service.requireRunning();
                        throw new IllegalArgumentException("broken");
                    }))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        assertThatThrownBy(service::requireRunning).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void whenTransactionIsOpen_thenNobodyWaitsInIt() {
        ExpressionWorkService service = new ExpressionWorkService();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> service.run(caller(1), () -> "done")).isInstanceOf(IllegalStateException.class);
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    private CompletableFuture<Void> start(ExpressionWorkService service, long person, int calls)
            throws InterruptedException {
        CountDownLatch started = new CountDownLatch(calls);
        CompletableFuture<Void> last = null;
        for (int call = 0; call < calls; call++) {
            last = CompletableFuture.runAsync(
                    () -> service.run(caller(person), () -> {
                        started.countDown();
                        return waitForEnd();
                    }),
                    threads);
        }
        started.await();
        return last;
    }

    private Object waitForEnd() {
        try {
            finish.await();
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static void pause() {
        try {
            TimeUnit.MILLISECONDS.sleep(20);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void assertBusy(Runnable call) {
        assertThatThrownBy(call::run)
                .isInstanceOfSatisfying(
                        ApiException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo(ErrorCode.SERVER_BUSY));
    }

    private static Caller caller(long userId) {
        return new Caller(userId, 0, false, null);
    }
}
