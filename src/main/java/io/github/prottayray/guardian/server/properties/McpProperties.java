package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// The URL is where coding agents reach this server. When it is empty, that is the address of the console.
@Validated
@ConfigurationProperties("guardian.mcp")
public record McpProperties(
        boolean enabled,

        @NotNull @Pattern(
                regexp = "(https?://[^\\s?#@]*[^\\s?#@/])?",
                message = "must be an address like https://guardian.example.com/mcp, without a slash at the end")
        String url) {}
