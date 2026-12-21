package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.properties.EditorProperties;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Repository
@RequiredArgsConstructor
public class EditorSessionRepository {

    private static final RedisScript<Long> CREATE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'revision', ARGV[1], 'session', ARGV[2])
            return redis.call('PEXPIRE', KEYS[1], ARGV[3])
            """, Long.class);

    private static final RedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'revision') ~= ARGV[1] then
                return 0
            end
            redis.call('HSET', KEYS[1], 'revision', ARGV[2], 'session', ARGV[3])
            redis.call('PEXPIRE', KEYS[1], ARGV[4])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final EditorProperties properties;

    public Optional<EditorSession> find(UUID id) {
        return Optional.ofNullable(redis.<String, String>opsForHash().get(key(id), "session"))
                .map(json -> jsonMapper.readValue(json, EditorSession.class));
    }

    public void create(EditorSession session) {
        redis.execute(
                CREATE_SCRIPT,
                List.of(key(session.id())),
                Long.toString(session.editRevision()),
                serialize(session),
                ttlMillis());
        log.debug("Stored editing session {}", session.id());
    }

    // Returns false when another request has changed the session since the expected revision.
    public boolean replace(EditorSession session, long expectedRevision) {
        Long written = redis.execute(
                REPLACE_SCRIPT,
                List.of(key(session.id())),
                Long.toString(expectedRevision),
                Long.toString(session.editRevision()),
                serialize(session),
                ttlMillis());
        boolean replaced = Long.valueOf(1).equals(written);
        log.debug("Editing session {} replaced at revision {}: {}", session.id(), expectedRevision, replaced);
        return replaced;
    }

    public void delete(UUID id) {
        redis.delete(key(id));
    }

    private String serialize(EditorSession session) {
        String json = jsonMapper.writeValueAsString(session);
        if (json.length() > Limits.EDITOR_SESSION_CHARACTERS) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "The flow is too large");
        }
        return json;
    }

    private String ttlMillis() {
        return Long.toString(properties.sessionTtl().toMillis());
    }

    private static String key(UUID id) {
        return RedisKeys.EDITOR_SESSION + id;
    }
}
