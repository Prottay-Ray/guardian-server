package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import io.github.prottayray.guardian.server.util.Hashing;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

// Remembers which sign-ins the identity provider ended, for as long as a session can last.
@Slf4j
@Repository
@RequiredArgsConstructor
public class SsoLogoutRepository {

    private final StringRedisTemplate redis;

    public void addSession(String sessionId, long now, Duration lifetime) {
        add("SESSION:", sessionId, now, lifetime);
    }

    public void addSubject(String subject, long now, Duration lifetime) {
        add("SUBJECT:", subject, now, lifetime);
    }

    public boolean hasEnded(@Nullable String sessionId, String subject, long signedInAt) {
        return isAfter(sessionId == null ? null : redis.opsForValue().get(key("SESSION:", sessionId)), signedInAt)
                || isAfter(redis.opsForValue().get(key("SUBJECT:", subject)), signedInAt);
    }

    private void add(String kind, String value, long now, Duration lifetime) {
        redis.opsForValue().set(key(kind, value), Long.toString(now), lifetime);
        log.debug("Stored that the identity provider ended a sign-in");
    }

    private static boolean isAfter(@Nullable String endedAt, long signedInAt) {
        return endedAt != null && Long.parseLong(endedAt) >= signedInAt;
    }

    private static String key(String kind, String value) {
        return RedisKeys.SSO_LOGOUTS + kind + Hashing.sha256Hex(value);
    }
}
