package io.github.prottayray.guardian.server.properties;

import io.github.prottayray.guardian.server.enums.SmtpEncryption;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

// Deployment tools often pass empty values for settings that nobody filled in, so those get their default here.
@Validated
@ConfigurationProperties("guardian.smtp")
public record SmtpProperties(
        Boolean enabled,
        String host,
        @Min(1) @Max(MAX_PORT) Integer port,
        String username,
        String password,
        SmtpEncryption encryption,
        Boolean skipVerify,
        String fromAddress,
        String fromName,
        String ehloIdentity) {

    private static final int MAX_PORT = 65_535;
    private static final int SUBMISSION_PORT = 587;

    public SmtpProperties {
        enabled = Objects.requireNonNullElse(enabled, false);
        port = Objects.requireNonNullElse(port, SUBMISSION_PORT);
        encryption = Objects.requireNonNullElse(encryption, SmtpEncryption.STARTTLS);
        skipVerify = Objects.requireNonNullElse(skipVerify, false);
        fromName = StringUtils.hasText(fromName) ? fromName : "Guardian";
    }

    public boolean isUsable() {
        return enabled && StringUtils.hasText(host) && StringUtils.hasText(fromAddress);
    }

    @Override
    public String toString() {
        return "SmtpProperties[enabled=" + enabled + ", host=" + host + ", port=" + port + "]";
    }
}
