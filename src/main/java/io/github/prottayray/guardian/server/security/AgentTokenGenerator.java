package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;

// The same tokens as from the console, only with a shorter life.
@RequiredArgsConstructor
public class AgentTokenGenerator implements OAuth2TokenGenerator<OAuth2Token> {

    private static final Duration LIFETIME = Duration.ofHours(1);

    private final Clock clock;

    @Override
    public @Nullable OAuth2Token generate(OAuth2TokenContext context) {
        Instant now = clock.instant();
        if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
            // Spring Security makes an access token only for an authorization that it found.
            Instant end = AgentAuthorizationFactory.require(
                    Objects.requireNonNull(context.getAuthorization()), AgentAuthorizationFactory.END);
            Instant expiresAt = now.plus(LIFETIME);
            return new OAuth2AccessToken(
                    OAuth2AccessToken.TokenType.BEARER,
                    AgentSecret.generate().value(),
                    now,
                    end.isBefore(expiresAt) ? end : expiresAt,
                    context.getAuthorizedScopes());
        }
        return new OAuth2RefreshToken(nextRefreshSecret(context).value(), now);
    }

    private static AgentRefreshSecret nextRefreshSecret(OAuth2TokenContext context) {
        return context.getAuthorizationGrant() instanceof OAuth2RefreshTokenAuthenticationToken used
                ? AgentRefreshSecret.parse(used.getRefreshToken()).orElseThrow().next()
                : AgentRefreshSecret.generate();
    }
}
