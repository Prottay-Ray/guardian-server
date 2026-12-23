package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.EditorSessionSummary;
import io.github.prottayray.guardian.server.properties.EditorProperties;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Repository
@RequiredArgsConstructor
public class EditorSessionRepository {

    private static final String SESSION_FIELD = "session";
    private static final String SUMMARY_FIELD = "summary";

    /*
     * Writes a session and its entry in the owner's index, a sorted set scored by expiry.
     * The index outlives its newest session, and expired entries are dropped on every write.
     */
    private static final String WRITE = """
            redis.call('HSET', KEYS[1], 'revision', ARGV[1], 'session', ARGV[2], 'summary', ARGV[3])
            redis.call('PEXPIRE', KEYS[1], ARGV[4])
            local time = redis.call('TIME')
            local now = time[1] * 1000 + math.floor(time[2] / 1000)
            redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)
            redis.call('ZADD', KEYS[2], now + ARGV[4], ARGV[5])
            if redis.call('PTTL', KEYS[2]) < tonumber(ARGV[4]) then
                redis.call('PEXPIRE', KEYS[2], ARGV[4])
            end
            return 1
            """;

    private static final RedisScript<Long> CREATE_SCRIPT = new DefaultRedisScript<>(WRITE, Long.class);

    private static final RedisScript<Long> REPLACE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'revision') ~= ARGV[6] then
                return 0
            end
            """ + WRITE, Long.class);

    private static final RedisScript<Long> DELETE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('ZREM', KEYS[2], ARGV[1])
            return redis.call('DEL', KEYS[1])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final EditorProperties properties;

    public Optional<EditorSession> find(UUID id) {
        return Optional.ofNullable(redis.<String, String>opsForHash().get(key(id), SESSION_FIELD))
                .map(json -> jsonMapper.readValue(json, EditorSession.class));
    }

    // The most recently changed session comes first.
    public List<EditorSessionSummary> findByOwner(long ownerId) {
        Set<String> ids = redis.opsForZSet().reverseRange(indexKey(ownerId), 0, -1);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        byte[] field = SUMMARY_FIELD.getBytes(StandardCharsets.UTF_8);
        List<Object> summaries = redis.executePipelined((RedisCallback<Object>) connection -> {
            ids.forEach(id -> connection
                    .hashCommands()
                    .hGet((RedisKeys.EDITOR_SESSION + id).getBytes(StandardCharsets.UTF_8), field));
            return null;
        });
        log.debug("Found {} indexed editing sessions of user {}", ids.size(), ownerId);
        // A session that expired since the last write is still indexed, but has no summary.
        return summaries.stream()
                .filter(Objects::nonNull)
                .map(json -> jsonMapper.readValue((String) json, EditorSessionSummary.class))
                .toList();
    }

    public void create(EditorSession session) {
        redis.execute(CREATE_SCRIPT, keys(session), writeArguments(session).toArray());
        log.debug("Stored editing session {}", session.id());
    }

    // Returns false when another request has changed the session since the expected revision.
    public boolean replace(EditorSession session, long expectedRevision) {
        List<String> arguments = new ArrayList<>(writeArguments(session));
        arguments.add(Long.toString(expectedRevision));
        Long written = redis.execute(REPLACE_SCRIPT, keys(session), arguments.toArray());
        boolean replaced = Long.valueOf(1).equals(written);
        log.debug("Editing session {} replaced at revision {}: {}", session.id(), expectedRevision, replaced);
        return replaced;
    }

    public void delete(EditorSession session) {
        redis.execute(DELETE_SCRIPT, keys(session), session.id().toString());
        log.debug("Deleted editing session {}", session.id());
    }

    private List<String> writeArguments(EditorSession session) {
        return List.of(
                Long.toString(session.editRevision()),
                serialize(session),
                jsonMapper.writeValueAsString(session.summary()),
                Long.toString(properties.sessionTtl().toMillis()),
                session.id().toString());
    }

    private String serialize(EditorSession session) {
        String json = jsonMapper.writeValueAsString(session);
        if (json.length() > Limits.EDITOR_SESSION_CHARACTERS) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "The flow is too large");
        }
        return json;
    }

    private static List<String> keys(EditorSession session) {
        return List.of(key(session.id()), indexKey(session.ownerId()));
    }

    private static String key(UUID id) {
        return RedisKeys.EDITOR_SESSION + id;
    }

    private static String indexKey(long ownerId) {
        return RedisKeys.EDITOR_SESSIONS_OF_USER + ownerId;
    }
}
