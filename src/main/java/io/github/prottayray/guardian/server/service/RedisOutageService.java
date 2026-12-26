package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.model.RedisState;
import io.github.prottayray.guardian.server.repository.RedisProbeRepository;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

/*
 * Lets requests of SDKs go on without Redis. The first ones that notice an outage wait for its timeout. From then on,
 * nobody asks Redis until the probe says that it works again, so thousands of instances do not wait one by one.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisOutageService implements SmartLifecycle {

    private static final Duration PROBE_PAUSE = Duration.ofSeconds(1);

    private final RedisProbeRepository repository;
    private final AtomicReference<RedisState> state =
            new AtomicReference<>(new RedisState(false, false, System.nanoTime()));
    private final AtomicBoolean running = new AtomicBoolean();
    // Of its own, so that no other work in the background delays the probe.
    private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

    // Empty when Redis does not work. The answer must not be null.
    public <T> Optional<T> ask(Supplier<T> question) {
        RedisState before = state.get();
        if (before.isDown()) {
            return Optional.empty();
        }
        try {
            return Optional.of(question.get());
        } catch (DataAccessException exception) {
            if (!DataFailures.isOutage(exception)) {
                throw exception;
            }
            begin(before, exception);
            return Optional.empty();
        }
    }

    // Whether Redis worked at least once since the start, so that its address and password are right.
    public boolean wasReached() {
        return state.get().wasReached();
    }

    @Override
    public void start() {
        scheduler.setThreadNamePrefix("redis-probe-");
        scheduler.setDaemon(true);
        scheduler.initialize();
        running.set(true);
        scheduler.scheduleWithFixedDelay(this::probe, PROBE_PAUSE);
        log.debug("Asking Redis every {} whether it works", PROBE_PAUSE);
    }

    // Before the connection to Redis is closed, which would look like an outage.
    @Override
    public void stop() {
        running.set(false);
        scheduler.shutdown();
        log.debug("Stopped asking Redis whether it works");
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    private void probe() {
        RedisState before = state.get();
        try {
            repository.probe();
            end(before);
        } catch (DataAccessException exception) {
            if (!before.isDown()) {
                begin(before, exception);
            }
        }
    }

    // Only one caller succeeds, and none whose question is from before the last change.
    private void begin(RedisState before, DataAccessException exception) {
        if (running.get()
                && state.compareAndSet(before, new RedisState(before.wasReached(), true, System.nanoTime()))) {
            log.error(
                    "Redis does not work. SDKs still get their flows, without the check for repeated requests, and "
                            + "all other requests that need Redis get 503. {}",
                    DataFailures.describe(exception));
        }
    }

    private void end(RedisState before) {
        if (before.wasReached() && !before.isDown()) {
            return;
        }
        if (state.compareAndSet(before, new RedisState(true, false, System.nanoTime())) && before.isDown()) {
            log.info(
                    "Redis works again after {} s",
                    Duration.ofNanos(System.nanoTime() - before.changedAt()).toSeconds());
        }
    }
}
