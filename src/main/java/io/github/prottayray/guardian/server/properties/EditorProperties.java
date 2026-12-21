package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.editor")
public record EditorProperties(@NotNull Duration sessionTtl) {}
