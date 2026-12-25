package io.github.prottayray.guardian.server.security;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import io.github.prottayray.guardian.server.model.LogoutTokenReader;
import io.github.prottayray.guardian.server.model.SsoLogout;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

// Checks the tokens that the provider signs: that somebody signed in, and that a sign-in ended.
@Slf4j
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
public class SsoTokenDecoder implements LogoutTokenReader {

    private static final String LOGOUT_EVENT = "http://schemas.openid.net/event/backchannel-logout";
    private static final Duration LOGOUT_VALIDITY = Duration.ofMinutes(5);
    private static final int TIMEOUT_MS = (int) SsoRequests.TIMEOUT.toMillis();
    private static final int KEYS_SIZE = 256 * 1024;

    private final SsoProvider provider;
    private final Clock clock;
    private final SingletonSupplier<JwtDecoder> idTokenDecoder;
    private final SingletonSupplier<JwtDecoder> logoutTokenDecoder;

    public SsoTokenDecoder(SsoProvider provider, Clock clock) {
        this.provider = provider;
        this.clock = clock;
        idTokenDecoder = SingletonSupplier.of(
                () -> decoder(provider.registration(), new OidcIdTokenValidator(provider.registration())));
        logoutTokenDecoder = SingletonSupplier.of(() -> decoder(
                provider.registration(),
                new JwtIssuerValidator(
                        provider.registration().getProviderDetails().getIssuerUri())));
    }

    // They keep the keys of the provider, so there is one for all sign-ins.
    public JwtDecoder idTokens() {
        return idTokenDecoder.obtain();
    }

    @Override
    public SsoLogout read(String token) {
        Jwt jwt;
        try {
            jwt = logoutTokenDecoder.obtain().decode(token);
        } catch (JwtException exception) {
            throw new IllegalArgumentException("The provider did not sign this", exception);
        }
        requireLogout(jwt);
        SsoLogout logout = new SsoLogout(jwt.getClaimAsString("sid"), jwt.getSubject());
        if (logout.sessionId() == null && logout.subject() == null) {
            throw new IllegalArgumentException("Nobody is named");
        }
        log.debug("Read a logout token");
        return logout;
    }

    // An ID token of the same provider must not work here. It has a nonce and no event.
    private void requireLogout(Jwt jwt) {
        Instant issuedAt = jwt.getIssuedAt();
        boolean isLogout = jwt.getClaims().get("events") instanceof Map<?, ?> events
                && events.containsKey(LOGOUT_EVENT)
                && !jwt.hasClaim("nonce");
        boolean isForGuardian = jwt.getAudience() != null
                && jwt.getAudience().contains(provider.registration().getClientId());
        boolean isRecent = issuedAt != null && issuedAt.plus(LOGOUT_VALIDITY).isAfter(clock.instant());
        if (!isLogout || !isForGuardian || !isRecent) {
            throw new IllegalArgumentException("This is no logout token for Guardian");
        }
    }

    // All of these algorithms have a public key. With a shared one, everybody who knows it could sign. The type of a
    // token is not checked, because not every provider names it. The claims show what it is for.
    private static JwtDecoder decoder(ClientRegistration registration, OAuth2TokenValidator<Jwt> validator) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(keys(registration))
                .jwsAlgorithms(all -> all.addAll(Arrays.asList(SignatureAlgorithm.values())))
                .jwtProcessorCustomizer(tokens -> tokens.setJWSTypeVerifier((type, context) -> {}))
                .build();
        decoder.setJwtValidator(validator);
        return decoder;
    }

    // Asks again for an unknown key, but not for every token, because anybody can send one.
    private static JWKSource<SecurityContext> keys(ClientRegistration registration) {
        try {
            URL address =
                    URI.create(registration.getProviderDetails().getJwkSetUri()).toURL();
            return JWKSourceBuilder.create(address, new DefaultResourceRetriever(TIMEOUT_MS, TIMEOUT_MS, KEYS_SIZE))
                    .build();
        } catch (MalformedURLException exception) {
            throw new IllegalStateException("The provider has no valid address for its keys", exception);
        }
    }
}
