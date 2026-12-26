package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.model.AgentCode;
import io.github.prottayray.guardian.server.model.AgentConsent;
import io.github.prottayray.guardian.server.model.AgentSignIn;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

// What happens between the question of a program and its first token. Everything here ends after some minutes.
@Slf4j
@Repository
@RequiredArgsConstructor
public class AgentSignInRepository {

    private static final RedisScript<Long> ADD_CODE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'consent', ARGV[1])
            return redis.call('PEXPIRE', KEYS[1], ARGV[2])
            """, Long.class);
    private static final RedisScript<Long> USE_CODE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 or redis.call('HGET', KEYS[1], 'token') then
                return 0
            end
            redis.call('HSET', KEYS[1], 'token', ARGV[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public void addRequest(String id, AgentSignIn signIn, Duration ttl) {
        redis.opsForValue().set(requestKey(id), jsonMapper.writeValueAsString(signIn), ttl);
        log.debug("Stored a request of a coding agent");
    }

    public Optional<AgentSignIn> findRequest(String id) {
        return Optional.ofNullable(redis.opsForValue().get(requestKey(id)))
                .map(json -> jsonMapper.readValue(json, AgentSignIn.class));
    }

    public Duration timeLeft(String id) {
        Long milliseconds = redis.getExpire(requestKey(id), TimeUnit.MILLISECONDS);
        return Duration.ofMillis(milliseconds == null ? 0 : Math.max(0, milliseconds));
    }

    // Only one answer counts, so this says whether it was there.
    public boolean removeRequest(String id) {
        return Boolean.TRUE.equals(redis.delete(requestKey(id)));
    }

    public void addCode(String code, AgentConsent consent, Duration ttl) {
        redis.execute(
                ADD_CODE_SCRIPT,
                List.of(codeKey(code)),
                jsonMapper.writeValueAsString(consent),
                Long.toString(ttl.toMillis()));
        log.debug("Stored the consent of user {}", consent.userId());
    }

    public Optional<AgentCode> findCode(String code) {
        Map<String, String> fields = redis.<String, String>opsForHash().entries(codeKey(code));
        String token = fields.get("token");
        return Optional.ofNullable(fields.get("consent"))
                .map(json -> new AgentCode(
                        jsonMapper.readValue(json, AgentConsent.class), token == null ? null : Long.valueOf(token)));
    }

    // False when somebody else was faster.
    public boolean useCode(String code, long tokenId) {
        Long used = redis.execute(USE_CODE_SCRIPT, List.of(codeKey(code)), Long.toString(tokenId));
        return Long.valueOf(1).equals(used);
    }

    private static String requestKey(String id) {
        return RedisKeys.AGENT_REQUESTS + Hashing.sha256Hex(id);
    }

    private static String codeKey(String code) {
        return RedisKeys.AGENT_CODES + Hashing.sha256Hex(code);
    }
}
