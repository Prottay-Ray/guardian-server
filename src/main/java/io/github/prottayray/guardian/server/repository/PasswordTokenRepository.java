package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.RedemptionResult;
import io.github.prottayray.guardian.server.model.PasswordRedemption;
import io.github.prottayray.guardian.server.model.PendingPasswordLink;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Repository
@RequiredArgsConstructor
public class PasswordTokenRepository {

    // Every link has its own validity. Redis only removes all of them together, with the one that lasts longest, so
    // links that ended earlier go when one is added.
    private static final RedisScript<Long> ADD_SCRIPT = new DefaultRedisScript<>("""
            local links = redis.call('HGETALL', KEYS[1])
            for index = 1, #links, 2 do
                if cjson.decode(links[index + 1]).expiresAtMs <= tonumber(ARGV[4]) then
                    redis.call('HDEL', KEYS[1], links[index])
                end
            end
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            if redis.call('PTTL', KEYS[1]) < tonumber(ARGV[3]) then
                redis.call('PEXPIRE', KEYS[1], ARGV[3])
            end
            return 1
            """, Long.class);

    private static final RedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            return redis.call('PEXPIRE', KEYS[1], ARGV[3])
            """, Long.class);

    // Counting wrong codes in the same step keeps parallel requests from getting more attempts.
    private static final RedisScript<Long> REDEEM_SCRIPT = new DefaultRedisScript<>("""
            local stored = redis.call('HGET', KEYS[1], ARGV[1])
            local link = stored and cjson.decode(stored)
            if not link or link.expiresAtMs <= tonumber(ARGV[4]) then
                return -1
            end
            if link.codeHash == '' or link.codeHash == ARGV[2] then
                redis.call('DEL', KEYS[1])
                return link.authenticationVersion
            end
            link.wrongCodes = link.wrongCodes + 1
            if link.wrongCodes >= tonumber(ARGV[3]) then
                redis.call('HDEL', KEYS[1], ARGV[1])
                return -1
            end
            redis.call('HSET', KEYS[1], ARGV[1], cjson.encode(link))
            return -2
            """, Long.class);

    private static final Map<Long, RedemptionResult> REJECTIONS =
            Map.of(-1L, RedemptionResult.INVALID_LINK, -2L, RedemptionResult.WRONG_CODE);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    // Keeps the links that the user already has.
    public void add(long userId, String token, @Nullable String code, long authenticationVersion, Duration ttl) {
        store(ADD_SCRIPT, userId, token, toPending(token, code, authenticationVersion, ttl), ttl);
    }

    public void replaceAll(long userId, String token, @Nullable String code, long authenticationVersion, Duration ttl) {
        store(REPLACE_SCRIPT, userId, token, toPending(token, code, authenticationVersion, ttl), ttl);
    }

    public Optional<PendingPasswordLink> find(long userId, String token) {
        String stored = redis.<String, String>opsForHash().get(key(userId), Hashing.sha256Hex(token));
        return Optional.ofNullable(stored)
                .map(json -> jsonMapper.readValue(json, PendingPasswordLink.class))
                .filter(link -> link.expiresAtMs() > clock.millis());
    }

    public PasswordRedemption redeem(long userId, String token, @Nullable String code) {
        long answer = redis.execute(
                REDEEM_SCRIPT,
                List.of(key(userId)),
                Hashing.sha256Hex(token),
                hashOf(token, code),
                Integer.toString(Limits.PASSWORD_CODE_ATTEMPTS),
                Long.toString(clock.millis()));
        RedemptionResult result = REJECTIONS.getOrDefault(answer, RedemptionResult.ACCEPTED);
        log.debug("Redeemed password token of user {}: {}", userId, result);
        return new PasswordRedemption(result, answer);
    }

    public void delete(long userId) {
        redis.delete(key(userId));
    }

    private PendingPasswordLink toPending(
            String token, @Nullable String code, long authenticationVersion, Duration ttl) {
        String codeHash = code == null ? "" : hashOf(token, code);
        return new PendingPasswordLink(codeHash, authenticationVersion, clock.millis() + ttl.toMillis(), 0);
    }

    private void store(RedisScript<Long> script, long userId, String token, PendingPasswordLink link, Duration ttl) {
        redis.execute(
                script,
                List.of(key(userId)),
                Hashing.sha256Hex(token),
                jsonMapper.writeValueAsString(link),
                Long.toString(ttl.toMillis()),
                Long.toString(clock.millis()));
        log.debug("Stored password token of user {}", userId);
    }

    // A code alone has too few possibilities to be safe as a hash, so the token is part of it.
    private static String hashOf(String token, @Nullable String code) {
        return Hashing.sha256Hex(token + ":" + code);
    }

    private static String key(long userId) {
        return RedisKeys.PASSWORD_LINKS + userId;
    }
}
