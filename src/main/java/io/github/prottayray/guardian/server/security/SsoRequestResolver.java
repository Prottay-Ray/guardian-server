package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.SsoException;
import io.github.prottayray.guardian.server.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

// Builds the request that takes a browser to the identity provider.
@Slf4j
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
public class SsoRequestResolver implements OAuth2AuthorizationRequestResolver {

    // The provider has to ask for the password again, and to say when it did.
    private static final Map<String, Object> ASK_AGAIN = Map.of("prompt", "login", "max_age", "0");

    private final OAuth2AuthorizationRequestResolver requests;
    private final RateLimitService rateLimits;
    private final Clock clock;

    public SsoRequestResolver(SsoProvider provider, RateLimitService rateLimits, Clock clock) {
        requests = new DefaultOAuth2AuthorizationRequestResolver(id -> provider.registration(), ApiPaths.SSO);
        this.rateLimits = rateLimits;
        this.clock = clock;
    }

    @Override
    public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return ApiPaths.SSO.equals(request.getServletPath()) ? resolve(request, "guardian") : null;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        limit(request.getRemoteAddr());
        SsoAttempts.start(request, clock.instant());
        OAuth2AuthorizationRequest authorization = requests.resolve(request, registrationId);
        log.debug("Sending somebody to the identity provider");
        return SsoAttempts.isConfirmation(request)
                ? OAuth2AuthorizationRequest.from(authorization)
                        .additionalParameters(parameters -> parameters.putAll(ASK_AGAIN))
                        .build()
                : authorization;
    }

    private void limit(String address) {
        try {
            rateLimits.check(RateLimitedAction.SSO, RateLimitScope.IP, address);
        } catch (ApiException exception) {
            throw new SsoException(SsoProblem.RATE_LIMITED, exception);
        }
    }
}
