package io.github.prottayray.guardian.server.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

// The names are those of guardian-java-sdk where they mean the same. An empty value is the same as none.
@Validated
@ConfigurationProperties("guardian.redis")
public record RedisProperties(
        @NotBlank String host,
        @Min(1) @Max(MAX_PORT) int port,
        @Min(0) int database,
        String username,
        String password,
        @Valid Sentinel sentinel,
        @Valid Ssl ssl) {

    private static final int MAX_PORT = 65_535;

    public record Sentinel(String master, List<String> nodes, String username, String password) {

        public Sentinel {
            nodes = Objects.requireNonNullElse(nodes, List.of());
        }

        public boolean isUsed() {
            return StringUtils.hasText(master) || !nodes.isEmpty();
        }

        @AssertTrue(message = "needs both the name of the master and the nodes") public boolean isComplete() {
            return StringUtils.hasText(master) != nodes.isEmpty();
        }

        @Override
        public String toString() {
            return "Sentinel[master=" + master + ", nodes=" + nodes + "]";
        }
    }

    // Each certificate is a PEM file. A certificate of Guardian itself is only for a Redis that asks for one.
    public record Ssl(Boolean enabled, String certificateAuthority, String certificate, String privateKey) {

        public Ssl {
            enabled = Objects.requireNonNullElseGet(
                    enabled, () -> StringUtils.hasText(certificateAuthority) || StringUtils.hasText(certificate));
        }

        @AssertTrue(message = "needs both the certificate and its private key") public boolean isComplete() {
            return StringUtils.hasText(certificate) == StringUtils.hasText(privateKey);
        }

        // Spring also accepts the key itself in place of its file.
        @Override
        public String toString() {
            return "Ssl[enabled=" + enabled + "]";
        }
    }

    @Override
    public String toString() {
        return "RedisProperties[host=" + host + ", port=" + port + ", sentinel=" + sentinel + "]";
    }
}
