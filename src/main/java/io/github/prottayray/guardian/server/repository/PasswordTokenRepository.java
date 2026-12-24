package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.RedemptionResult;
import io.github.prottayray.guardian.server.model.PasswordRedemption;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Slf4j
@Repository
@RequiredArgsConstructor
public class PasswordTokenRepository {

    private static final RedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'tokenHash', ARGV[1], 'codeHash', ARGV[2], 'authenticationVersion', ARGV[3])
            return redis.call('PEXPIRE', KEYS[1], ARGV[4])
            """, Long.class);

    // Counting wrong codes in the same step keeps parallel requests from getting more attempts.
    private static final RedisScript<Long> REDEEM_SCRIPT = new DefaultRedisScript<>("""
            local link = redis.call('HMGET', KEYS[1], 'tokenHash', 'codeHash', 'authenticationVersion')
            if link[1] ~= ARGV[1] then
                return -1
            end
            if not link[2] or link[2] == '' or link[2] == ARGV[2] then
                redis.call('DEL', KEYS[1])
                return tonumber(link[3])
            end
            if redis.call('HINCRBY', KEYS[1], 'wrongCodes', 1) >= tonumber(ARGV[3]) then
                redis.call('DEL', KEYS[1])
                return -1
            end
            return -2
            """, Long.class);
    private static final Map<Long, RedemptionResult> REJECTIONS =
            Map.of(-1L, RedemptionResult.INVALID_LINK, -2L, RedemptionResult.WRONG_CODE);

    private final StringRedisTemplate redis;

    public void replace(long userId, String token, @Nullable String code, long authenticationVersion, Duration ttl) {
        redis.execute(
                REPLACE_SCRIPT,
                List.of(key(userId)),
                Hashing.sha256Hex(token),
                code == null ? "" : hashOf(token, code),
                Long.toString(authenticationVersion),
                Long.toString(ttl.toMillis()));
        log.debug("Stored password token of user {}", userId);
    }

    public boolean matches(long userId, String token) {
        String storedHash = redis.<String, String>opsForHash().get(key(userId), "tokenHash");
        return Hashing.sha256Hex(token).equals(storedHash);
    }

    public boolean requiresCode(long userId) {
        return StringUtils.hasText(redis.<String, String>opsForHash().get(key(userId), "codeHash"));
    }

    public PasswordRedemption redeem(long userId, String token, @Nullable String code) {
        long answer = redis.execute(
                REDEEM_SCRIPT,
                List.of(key(userId)),
                Hashing.sha256Hex(token),
                hashOf(token, code),
                Integer.toString(Limits.PASSWORD_CODE_ATTEMPTS));
        RedemptionResult result = REJECTIONS.getOrDefault(answer, RedemptionResult.ACCEPTED);
        log.debug("Redeemed password token of user {}: {}", userId, result);
        return new PasswordRedemption(result, answer);
    }

    public void delete(long userId) {
        redis.delete(key(userId));
    }

    // A code alone has too few possibilities to be safe as a hash, so the token is part of it.
    private static String hashOf(String token, @Nullable String code) {
        return Hashing.sha256Hex(token + ":" + code);
    }

    private static String key(long userId) {
        return RedisKeys.PASSWORD_ACTION + userId;
    }
}
