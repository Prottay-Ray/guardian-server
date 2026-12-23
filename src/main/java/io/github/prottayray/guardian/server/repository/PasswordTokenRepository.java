package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.PasswordAction;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Duration;
import java.util.List;
import java.util.OptionalLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

@Slf4j
@Repository
@RequiredArgsConstructor
public class PasswordTokenRepository {

    private static final RedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'tokenHash', ARGV[1], 'authenticationVersion', ARGV[2], 'action', ARGV[3])
            return redis.call('PEXPIRE', KEYS[1], ARGV[4])
            """, Long.class);

    private static final RedisScript<String> CONSUME_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'tokenHash') ~= ARGV[1] then
                return nil
            end
            local version = redis.call('HGET', KEYS[1], 'authenticationVersion')
            redis.call('DEL', KEYS[1])
            return version
            """, String.class);

    private final StringRedisTemplate redis;

    public void replace(long userId, String token, long authenticationVersion, PasswordAction action, Duration ttl) {
        redis.execute(
                REPLACE_SCRIPT,
                List.of(key(userId)),
                Hashing.sha256Hex(token),
                Long.toString(authenticationVersion),
                action.name(),
                Long.toString(ttl.toMillis()));
        log.debug("Stored {} token of user {}", action, userId);
    }

    public boolean matches(long userId, String token) {
        String storedHash = redis.<String, String>opsForHash().get(key(userId), "tokenHash");
        return Hashing.sha256Hex(token).equals(storedHash);
    }

    // Returns the authentication version the token was issued for.
    public OptionalLong consume(long userId, String token) {
        String version = redis.execute(CONSUME_SCRIPT, List.of(key(userId)), Hashing.sha256Hex(token));
        log.debug("Password token of user {} consumed: {}", userId, version != null);
        return version == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(version));
    }

    public void delete(long userId) {
        redis.delete(key(userId));
    }

    private static String key(long userId) {
        return RedisKeys.PASSWORD_ACTION + userId;
    }
}
