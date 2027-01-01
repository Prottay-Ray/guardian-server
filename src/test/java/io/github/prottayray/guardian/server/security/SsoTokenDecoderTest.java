package io.github.prottayray.guardian.server.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.nimbusds.jwt.JWTClaimsSet;
import io.github.prottayray.guardian.server.model.SsoLogout;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.support.SigningProvider;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Everybody can send a logout token, and the provider signs other tokens with the same key.
class SsoTokenDecoderTest {

    private static final String CLIENT = "guardian-console";

    private SigningProvider provider;
    private SsoTokenDecoder decoder;

    @BeforeEach
    void start() throws IOException {
        provider = new SigningProvider();
        decoder = new SsoTokenDecoder(providerAt(provider.address()), Clock.systemUTC());
    }

    @AfterEach
    void stop() {
        provider.close();
    }

    @Test
    void whenProviderNamesSession_thenOnlyThisOneEnds() {
        assertThat(read(claims -> claims.claim("sid", "s-1"))).isEqualTo(new SsoLogout(true, "s-1"));
    }

    @Test
    void whenProviderNamesOnlyPerson_thenAllTheirSessionsEnd() {
        assertThat(read(claims -> claims)).isEqualTo(new SsoLogout(false, "asha"));
    }

    @Test
    void whenTokenIsForSomethingElse_thenItIsRefused() {
        assertRefused(claims -> claims.claim("nonce", "of a sign-in"));
        assertRefused(claims -> claims.claim("events", null));
        assertRefused(claims -> claims.claim("events", Map.of("https://events.test/other", Map.of())));
        assertRefused(claims -> claims.audience("another-application"));
        assertRefused(claims -> claims.audience((String) null));
        assertRefused(claims -> claims.issuer("https://somebody-else.test"));
    }

    @Test
    void whenTokenIsOldOrHasNoTime_thenItIsRefused() {
        assertRefused(claims -> claims.issueTime(Date.from(Instant.now().minusSeconds(301))));
        assertRefused(claims -> claims.issueTime(null));
    }

    @Test
    void whenTokenNamesNobody_thenItIsRefused() {
        assertRefused(claims -> claims.subject(null));
    }

    @Test
    void whenSomebodyElseSignedToken_thenItIsRefused() {
        String token = provider.signWithOtherKey(logout().build());

        assertThatIllegalArgumentException().isThrownBy(() -> decoder.read(token));
    }

    @Test
    void whenProviderCallsItselfSomethingElse_thenItIsNotUsed() {
        SsoProvider other = providerAt(provider.address() + SigningProvider.OTHER_NAME);

        assertThatIllegalStateException().isThrownBy(other::registration).withMessageContaining("GUARDIAN_SSO_ISSUER");
    }

    private void assertRefused(UnaryOperator<JWTClaimsSet.Builder> change) {
        assertThatIllegalArgumentException().isThrownBy(() -> read(change));
    }

    private SsoLogout read(UnaryOperator<JWTClaimsSet.Builder> change) {
        return decoder.read(provider.sign(change.apply(logout()).build()));
    }

    private JWTClaimsSet.Builder logout() {
        return new JWTClaimsSet.Builder()
                .issuer(provider.address())
                .audience(CLIENT)
                .subject("asha")
                .issueTime(new Date())
                .claim("events", Map.of("http://schemas.openid.net/event/backchannel-logout", Map.of()));
    }

    private static SsoProvider providerAt(String issuer) {
        SsoProperties sso = new SsoProperties(
                true, issuer, CLIENT, "only for this test", null, List.of(), false, false, null, null);
        return new SsoProvider(sso, new GuardianProperties("https://console.test"));
    }
}
