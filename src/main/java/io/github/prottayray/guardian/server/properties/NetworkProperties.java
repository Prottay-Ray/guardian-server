package io.github.prottayray.guardian.server.properties;

import io.github.prottayray.guardian.server.model.NetworkRange;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Without console networks, the console can be used from everywhere.
@Validated
@ConfigurationProperties("guardian.network")
public record NetworkProperties(
        @NotNull List<NetworkRange> trustedProxies, @NotNull List<NetworkRange> consoleNetworks) {}
