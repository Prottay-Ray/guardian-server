package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

/*
 * Since when instances could reach a server without a gap. After Redis lost its data, or while no server worked, Redis
 * knows no instance although many can be there. This time then starts again, because it is only kept for seconds.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ListeningRepository {

    private static final Duration LONGEST_GAP = Duration.ofSeconds(30);

    private static final RedisScript<String> RENEW_SCRIPT = new DefaultRedisScript<>("""
            local since = redis.call('GET', KEYS[1]) or ARGV[1]
            redis.call('SET', KEYS[1], since, 'PX', ARGV[2])
            return since
            """, String.class);

    private final StringRedisTemplate redis;

    // Only call it when PostgreSQL works too, because an instance is not recorded without it.
    public Instant renew(Instant now) {
        String since = redis.execute(
                RENEW_SCRIPT,
                List.of(RedisKeys.SDK_LISTENING_SINCE),
                Long.toString(now.toEpochMilli()),
                Long.toString(LONGEST_GAP.toMillis()));
        log.trace("Listening to instances since {}", since);
        return Instant.ofEpochMilli(Long.parseLong(since));
    }
}
