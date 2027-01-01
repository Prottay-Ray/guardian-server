package io.github.prottayray.guardian.server.util;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

// Sends many commands and waits once for all answers, which come in the order of the commands, as text.
public final class RedisPipelines {

    private RedisPipelines() {}

    @SuppressWarnings("unchecked")
    public static <T> List<@Nullable T> ask(StringRedisTemplate redis, Consumer<RedisConnection> commands) {
        return (List<@Nullable T>) redis.executePipelined((RedisCallback<@Nullable Object>) connection -> {
            commands.accept(connection);
            return null;
        });
    }

    public static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
