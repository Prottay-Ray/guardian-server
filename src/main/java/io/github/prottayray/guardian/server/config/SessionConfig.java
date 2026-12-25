package io.github.prottayray.guardian.server.config;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

// Two releases share the sessions during an update, and their versions of Spring Security can store them differently.
@Slf4j
@Configuration(proxyBeanMethods = false)
public class SessionConfig {

    // The name is the one that Spring Session looks for.
    @Bean
    RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        return new ForgivingSerializer(new JdkSerializationRedisSerializer());
    }

    // Whoever has a session that cannot be read signs in again. Otherwise all of their requests would fail.
    private record ForgivingSerializer(RedisSerializer<Object> values) implements RedisSerializer<Object> {

        @Override
        public byte[] serialize(@Nullable Object value) {
            return values.serialize(value);
        }

        @Override
        public @Nullable Object deserialize(byte @Nullable [] stored) {
            try {
                return values.deserialize(stored);
            } catch (SerializationException exception) {
                log.warn("A session has a value that this release cannot read");
                return null;
            }
        }
    }
}
