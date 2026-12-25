package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Port 0 switches the metrics off.
@Validated
@ConfigurationProperties("guardian.metrics")
public record MetricsProperties(@Min(0) @Max(HIGHEST_PORT) int port) {

    static final int HIGHEST_PORT = 65_535;

    public boolean isEnabled() {
        return port > 0;
    }
}
