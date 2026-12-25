package io.github.prottayray.guardian.server.properties;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("guardian.secrets")
public record SecretsProperties(@NotBlank String activeKeyId, Map<String, String> keys, List<String> lostKeys) {

    public SecretsProperties {
        keys = keys.entrySet().stream()
                .filter(key -> StringUtils.hasText(key.getValue()))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        lostKeys = Objects.requireNonNullElse(lostKeys, List.of());
    }

    @Override
    public String toString() {
        return "SecretsProperties[activeKeyId=" + activeKeyId + ", keyIds=" + keys.keySet() + "]";
    }
}
