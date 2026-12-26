package io.github.prottayray.guardian.server.properties;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PropertiesTest {

    @EnableConfigurationProperties({AuditProperties.class, McpProperties.class, SdkProperties.class})
    static class Configuration {}

    @ParameterizedTest
    @ValueSource(
            strings = {
                "guardian.example.com",
                "ftp://guardian.example.com",
                "https://guardian.example.com/",
                "https://user@guardian.example.com",
                "https://guardian.example.com?x=1"
            })
    void whenServerAddressCannotBeUsedByAnSdk_thenServerDoesNotStart(String url) {
        assertThat(starts(url, "365d")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "https://guardian.example.com", "http://10.0.0.1:8080/guardian"})
    void whenServerAddressIsMissingOrValid_thenServerStarts(String url) {
        assertThat(starts(url, "365d")).isTrue();
    }

    @Test
    void whenRetentionIsTooShort_thenServerDoesNotStart() {
        assertThat(starts("", "30d")).isFalse();
        assertThat(starts("", "31d")).isTrue();
    }

    private static boolean starts(String url, String retention) {
        boolean[] started = new boolean[1];
        new ApplicationContextRunner()
                .withUserConfiguration(Configuration.class)
                .withPropertyValues(Map.of(
                                "guardian.sdk.timestamp-skew", "5m",
                                "guardian.sdk.url", url,
                                "guardian.mcp.url", url,
                                "guardian.mcp.client-hosts", "",
                                "guardian.audit.retention", retention)
                        .entrySet()
                        .stream()
                        .map(Object::toString)
                        .toArray(String[]::new))
                .run(context -> started[0] = context.getStartupFailure() == null);
        return started[0];
    }
}
