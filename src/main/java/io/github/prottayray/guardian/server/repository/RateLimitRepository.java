package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

@Slf4j
@Repository
@RequiredArgsConstructor
public class RateLimitRepository {

    private static final RedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    // The window can have ended in the meantime. A new counter would then never end.
    private static final RedisScript<Long> TAKE_BACK_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                return redis.call('DECR', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public long increment(RateLimitedAction action, RateLimitScope scope, String subject, Duration window) {
        Long count =
                redis.execute(INCREMENT_SCRIPT, List.of(key(action, scope, subject)), Long.toString(window.toMillis()));
        log.debug("Attempt {} of {} per {}", count, action, scope);
        return count;
    }

    public void takeBack(RateLimitedAction action, RateLimitScope scope, String subject) {
        Long count = redis.execute(TAKE_BACK_SCRIPT, List.of(key(action, scope, subject)));
        log.debug("Took back an attempt of {} per {}, which leaves {}", action, scope, count);
    }

    public void reset(RateLimitedAction action, RateLimitScope scope, String subject) {
        redis.delete(key(action, scope, subject));
    }

    private static String key(RateLimitedAction action, RateLimitScope scope, String subject) {
        return RedisKeys.RATE_LIMIT + action.getKey() + ":" + scope + ":" + subject;
    }
}
