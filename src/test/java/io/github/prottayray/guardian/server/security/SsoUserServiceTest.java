package io.github.prottayray.guardian.server.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.service.SsoSignInService;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

// Keycloak always asks again. Another provider could send somebody back who only had an old session there.
class SsoUserServiceTest {

    private static final Instant NOW = Instant.now();

    private final SsoSignInService signIns = mock(SsoSignInService.class);
    private final MockHttpServletRequest browser = new MockHttpServletRequest();
    private final SsoUserService users = new SsoUserService(
            signIns,
            new SsoProperties(
                    true, "https://provider.test", "guardian", "x", null, List.of(), false, false, null, null));

    @BeforeEach
    void comeBack() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(browser));
    }

    @AfterEach
    void leave() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void whenProviderDidNotAskAgain_thenNothingIsConfirmed() {
        browser.setParameter("confirm", "true");
        SsoAttempts.start(browser, NOW);

        assertRefused(null, SsoProblem.NOT_CONFIRMED);
        assertRefused(NOW.minusSeconds(61), SsoProblem.NOT_CONFIRMED);
        verifyNoInteractions(signIns);

        users.loadUser(signedInAt(NOW.minusSeconds(59)));
        verify(signIns).signIn(any(), any());
    }

    @Test
    void whenSomebodyOnlySignsIn_thenOldSessionAtTheProviderIsEnough() {
        SsoAttempts.start(browser, NOW);

        users.loadUser(signedInAt(null));

        verify(signIns).signIn(any(), any());
    }

    @Test
    void whenNobodyStartedHere_thenAnswerIsRefused() {
        assertRefused(NOW, SsoProblem.PROVIDER_FAILED);
        verifyNoInteractions(signIns);
    }

    @Test
    void whenProviderDoesNotSayWhoItIs_thenNobodySignsIn() {
        SsoAttempts.start(browser, NOW);
        OidcUserRequest known = signedInAt(NOW);
        // Nothing answers at this address.
        ClientRegistration provider = ClientRegistration.withClientRegistration(known.getClientRegistration())
                .userInfoUri("http://127.0.0.1:1/userinfo")
                .userNameAttributeName("sub")
                .build();

        assertSignInRefused(
                new OidcUserRequest(provider, known.getAccessToken(), known.getIdToken()), SsoProblem.PROVIDER_FAILED);
        verifyNoInteractions(signIns);
    }

    private void assertRefused(@Nullable Instant authenticatedAt, SsoProblem problem) {
        assertSignInRefused(signedInAt(authenticatedAt), problem);
    }

    private void assertSignInRefused(OidcUserRequest request, SsoProblem problem) {
        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> users.loadUser(request))
                .satisfies(
                        refusal -> assertThat(refusal.getError().getErrorCode()).isEqualTo(problem.name()));
    }

    private static OidcUserRequest signedInAt(@Nullable Instant authenticatedAt) {
        ClientRegistration provider = ClientRegistration.withRegistrationId("guardian")
                .clientId("guardian")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://console.test/callback")
                .authorizationUri("https://provider.test/authorize")
                .tokenUri("https://provider.test/token")
                .build();
        Instant expiry = NOW.plusSeconds(60);
        Map<String, Object> claims = new HashMap<>(Map.of("sub", "asha"));
        if (authenticatedAt != null) {
            claims.put("auth_time", authenticatedAt);
        }
        return new OidcUserRequest(
                provider,
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "x", NOW, expiry),
                new OidcIdToken("x", NOW, expiry, claims));
    }
}
