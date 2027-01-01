package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.properties.RedisProperties;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.pem.PemSslStoreBundle;
import org.springframework.boot.ssl.pem.PemSslStoreDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisNode;
import org.springframework.util.StringUtils;

// The properties of Spring do not accept empty values, which deployment tools pass for settings nobody filled in.
@Slf4j
@Configuration(proxyBeanMethods = false)
public class RedisConfig {

    private static final int SENTINEL_PORT = 26_379;

    @Bean
    DataRedisConnectionDetails redisConnection(RedisProperties redis) {
        log.info("Using Redis {} TLS: {}", redis.ssl().enabled() ? "with" : "without", redis);
        return new ConnectionDetails(redis, redis.ssl().enabled() ? readCertificates(redis.ssl()) : null);
    }

    private static SslBundle readCertificates(RedisProperties.Ssl ssl) {
        if (!StringUtils.hasText(ssl.certificateAuthority()) && !StringUtils.hasText(ssl.certificate())) {
            return SslBundle.systemDefault();
        }
        PemSslStoreDetails own = StringUtils.hasText(ssl.certificate())
                ? PemSslStoreDetails.forCertificate(ssl.certificate()).withPrivateKey(ssl.privateKey())
                : null;
        PemSslStoreDetails trusted = StringUtils.hasText(ssl.certificateAuthority())
                ? PemSslStoreDetails.forCertificate(ssl.certificateAuthority())
                : null;
        return SslBundle.of(new PemSslStoreBundle(own, trusted));
    }

    private static @Nullable String textOrNull(@Nullable String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    @RequiredArgsConstructor
    private static final class ConnectionDetails implements DataRedisConnectionDetails {

        private final RedisProperties redis;
        private final @Nullable SslBundle certificates;

        @Override
        public @Nullable String getUsername() {
            return textOrNull(redis.username());
        }

        @Override
        public @Nullable String getPassword() {
            return textOrNull(redis.password());
        }

        @Override
        public @Nullable SslBundle getSslBundle() {
            return certificates;
        }

        @Override
        public @Nullable Standalone getStandalone() {
            return redis.sentinel().isUsed() ? null : Standalone.of(redis.host(), redis.port(), redis.database());
        }

        @Override
        public @Nullable Sentinel getSentinel() {
            return redis.sentinel().isUsed() ? new SentinelDetails(redis) : null;
        }
    }

    @RequiredArgsConstructor
    private static final class SentinelDetails implements DataRedisConnectionDetails.Sentinel {

        private final RedisProperties redis;

        @Override
        public int getDatabase() {
            return redis.database();
        }

        @Override
        public String getMaster() {
            return redis.sentinel().master();
        }

        @Override
        public List<DataRedisConnectionDetails.Node> getNodes() {
            return redis.sentinel().nodes().stream()
                    .map(SentinelDetails::toNode)
                    .toList();
        }

        @Override
        public @Nullable String getUsername() {
            return textOrNull(redis.sentinel().username());
        }

        @Override
        public @Nullable String getPassword() {
            return textOrNull(redis.sentinel().password());
        }

        private static DataRedisConnectionDetails.Node toNode(String address) {
            RedisNode node = RedisNode.fromString(address.trim(), SENTINEL_PORT);
            // fromString refuses an address without a host, and fills in the port.
            return new DataRedisConnectionDetails.Node(
                    Objects.requireNonNull(node.getHost()), Objects.requireNonNull(node.getPort()));
        }
    }
}
