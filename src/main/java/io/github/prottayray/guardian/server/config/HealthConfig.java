package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.service.RedisOutageService;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class HealthConfig {

    // Its name in application.yaml is "redisReached".
    @Bean
    HealthIndicator redisReachedHealthIndicator(RedisOutageService redis) {
        return () -> Health.status(redis.wasReached() ? Status.UP : Status.DOWN).build();
    }
}
