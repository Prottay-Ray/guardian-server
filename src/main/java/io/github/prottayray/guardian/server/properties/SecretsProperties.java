package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.secrets")
public record SecretsProperties(
        @NotBlank String activeKeyId, @NotEmpty Map<String, String> keys) {

    @Override
    public String toString() {
        return "SecretsProperties[activeKeyId=" + activeKeyId + ", keyIds=" + keys.keySet() + "]";
    }
}
