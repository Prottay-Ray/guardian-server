package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.auth")
public record AuthProperties(
        @NotNull Duration sessionAbsoluteTimeout,
        @NotNull Duration reauthenticationWindow,
        @NotNull Duration setupTokenTtl,
        @NotNull Duration resetTokenTtl,
        @NotNull Duration rateLimitWindow,
        @Min(1) int attemptsPerAccount,
        @Min(1) int signInsPerAccount,
        @Min(1) int attemptsPerIp,
        @Min(1) int requestedEmailsPerAccount,
        @Min(1) int requestsPerAgent,
        @Min(1) int triesPerPerson,
        @Min(1) int ssoAttemptsPerIp,
        @Min(1) int agentSignInsPerIp) {}
