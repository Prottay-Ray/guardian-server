package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.audit")
public record AuditProperties(
        @NotNull Duration retention, @DefaultValue("true") boolean logLines) {

    private static final int MIN_DAYS = 30;

    @AssertTrue(message = "must be more than 30 days") public boolean isRetentionLongEnough() {
        return retention == null || retention.toDays() > MIN_DAYS;
    }
}
