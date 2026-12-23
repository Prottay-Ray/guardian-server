package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.sdk")
public record SdkProperties(@NotNull Duration timestampSkew) {}
