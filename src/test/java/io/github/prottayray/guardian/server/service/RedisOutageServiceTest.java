package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.repository.RedisProbeRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.RedisConnectionFailureException;

class RedisOutageServiceTest {

    private final AtomicBoolean works = new AtomicBoolean();
    private final RedisOutageService redis = new RedisOutageService(new RedisProbeRepository(null) {
        @Override
        public void probe() {
            if (!works.get()) {
                throw new RedisConnectionFailureException("refused");
            }
        }
    });

    @AfterEach
    void stop() {
        redis.stop();
    }

    // Otherwise an instance with a wrong address would replace those that work.
    @Test
    void whenRedisNeverWorked_thenItIsNotReached() {
        redis.start();
        waitUntil(() -> redis.ask(() -> true).isEmpty());
        assertThat(redis.wasReached()).isFalse();

        works.set(true);
        waitUntil(() -> redis.ask(() -> true).isPresent());
        assertThat(redis.wasReached()).isTrue();

        works.set(false);
        waitUntil(() -> redis.ask(() -> true).isEmpty());
        assertThat(redis.wasReached()).isTrue();
    }

    @Test
    void whenOneQuestionFails_thenNobodyElseAsksUntilTheProbeWorks() {
        AtomicInteger asked = new AtomicInteger();
        Supplier<Boolean> question = () -> {
            asked.incrementAndGet();
            throw new RedisConnectionFailureException("refused");
        };
        redis.start();
        waitUntil(() -> redis.ask(() -> true).isEmpty());

        for (int request = 0; request < 100; request++) {
            assertThat(redis.ask(question)).isEmpty();
        }

        assertThat(asked).hasValue(0);
    }

    @Test
    void whenQuestionFailsForAnotherReason_thenItIsNoOutage() {
        works.set(true);
        redis.start();
        waitUntil(redis::wasReached);

        assertThatThrownBy(() -> redis.ask(() -> {
                    throw new DuplicateKeyException("other");
                }))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(redis.ask(() -> true)).contains(true);
    }

    private static void waitUntil(BooleanSupplier condition) {
        Instant latest = Instant.now().plusSeconds(10);
        while (!condition.getAsBoolean()) {
            assertThat(Instant.now()).isBefore(latest);
            LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
        }
    }
}
