package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian")
public record GuardianProperties(@NotBlank String consoleUrl) {

    public String linkToFlow(long flowId) {
        return consoleUrl + "/flows/" + flowId;
    }
}
