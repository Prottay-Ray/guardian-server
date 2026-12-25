package io.github.prottayray.guardian.server.properties;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SsoPropertiesTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://login.example.com/realms/company",
                "https://login.microsoftonline.com/3f1c/v2.0",
                "http://localhost:8080/realms/guardian"
            })
    void whenIssuerBelongsToOneCompany_thenItIsAccepted(String issuer) {
        SsoProperties sso = of(issuer, true);

        assertThat(sso.isIssuerValid()).isTrue();
        assertThat(sso.isIssuerOfOneCompany()).isTrue();
        assertThat(sso.isCreationSafe()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "http://login.example.com",
                "http://localhost.evil.test",
                "https://user@login.example.com",
                "https://login.example.com?tenant=1",
                "login.example.com"
            })
    void whenIssuerIsNoSafeAddress_thenItIsRejected(String issuer) {
        assertThat(of(issuer, false).isIssuerValid()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"common", "organizations", "consumers"})
    void whenIssuerIsForEveryCompany_thenItIsRejected(String tenant) {
        assertThat(of("https://login.microsoftonline.com/" + tenant + "/v2.0", false)
                        .isIssuerOfOneCompany())
                .isFalse();
    }

    @Test
    void whenGoogleWouldCreateAccounts_thenItIsRejected() {
        assertThat(of("https://accounts.google.com", true).isCreationSafe()).isFalse();
        assertThat(of("https://accounts.google.com", false).isCreationSafe()).isTrue();
    }

    @Test
    void whenValuesAreEmpty_thenDefaultsAreUsed() {
        SsoProperties sso = new SsoProperties(null, "", "", "", "", List.of(), null, null, "", "");

        assertThat(sso.enabled()).isFalse();
        assertThat(sso.scopes()).containsExactly("openid", "email", "profile");
        assertThat(sso.groupsClaim()).isEqualTo("groups");
        assertThat(sso.managesRoles()).isFalse();
        assertThat(sso.isIssuerValid()).isTrue();
        assertThat(sso.isClientComplete()).isTrue();
    }

    @Test
    void whenPropertiesAreLogged_thenSecretIsHidden() {
        assertThat(of("https://login.example.com", false).toString()).doesNotContain("hidden-value");
    }

    private static SsoProperties of(String issuer, boolean createsAccounts) {
        return new SsoProperties(
                true, issuer, "guardian", "hidden-value", null, null, null, createsAccounts, null, null);
    }
}
