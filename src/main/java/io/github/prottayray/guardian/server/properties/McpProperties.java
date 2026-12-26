package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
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
        String url,

        @NotNull List<@Pattern(regexp = "[a-z0-9.-]+", message = "must be the name of a host like claude.ai") String>
                clientHosts) {

    public String addressBelow(String consoleUrl) {
        return url.isEmpty() ? consoleUrl + "/mcp" : url;
    }
}
