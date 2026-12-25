package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// The URL is where services reach this server. It is only shown to people, and can be empty.
@Validated
@ConfigurationProperties("guardian.sdk")
public record SdkProperties(
        @NotNull Duration timestampSkew,

        @NotNull @Pattern(
                regexp = "(https?://[^\\s?#@]*[^\\s?#@/])?",
                message = "must be an address like https://guardian.example.com, without a slash at the end")
        String url) {}
