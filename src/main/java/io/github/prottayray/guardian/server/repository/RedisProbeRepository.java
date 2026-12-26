package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

// Finds out whether Redis works.
@Slf4j
@Repository
@RequiredArgsConstructor
public class RedisProbeRepository {

    private static final Duration KEPT = Duration.ofMinutes(1);

    private final StringRedisTemplate redis;

    // Writes something, because a Redis that is full or only a copy still answers a PING.
    public void probe() {
        redis.opsForValue().set(RedisKeys.PROBE, "1", KEPT);
        log.trace("Redis works");
    }
}
