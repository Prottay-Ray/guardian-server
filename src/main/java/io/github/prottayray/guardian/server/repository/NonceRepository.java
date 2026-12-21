package io.github.prottayray.guardian.server.repository;

import io.github.prottayray.guardian.server.constant.RedisKeys;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Slf4j
@Repository
@RequiredArgsConstructor
public class NonceRepository {

    private final StringRedisTemplate redis;

    public boolean reserve(long credentialId, String nonce, Duration ttl) {
        String key = RedisKeys.SDK_NONCE + credentialId + ":" + nonce;
        boolean reserved = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, "1", ttl));
        log.debug("Nonce of credential {} reserved: {}", credentialId, reserved);
        return reserved;
    }
}
