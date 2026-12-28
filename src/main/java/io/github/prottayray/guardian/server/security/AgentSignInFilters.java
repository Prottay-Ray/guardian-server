package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.AgentAddresses;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.service.AgentClientService;
import io.github.prottayray.guardian.server.service.AgentConnectionService;
import io.github.prottayray.guardian.server.service.AgentGrantEndingService;
import io.github.prottayray.guardian.server.service.AgentGrantService;
import jakarta.servlet.Filter;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2TokenRevocationAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.PublicClientAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.web.OAuth2AuthorizationEndpointFilter;
import org.springframework.security.oauth2.server.authorization.web.OAuth2ClientAuthenticationFilter;
import org.springframework.security.oauth2.server.authorization.web.OAuth2TokenEndpointFilter;
import org.springframework.security.oauth2.server.authorization.web.OAuth2TokenRevocationEndpointFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.stereotype.Component;

/*
 * Puts the parts of the authorization server of Spring Security together that Guardian needs. Its own configuration
 * would add others, such as ID tokens, devices, and asking about a token.
 */
@Component
@ConditionalOnBooleanProperty("guardian.mcp.enabled")
@RequiredArgsConstructor
public class AgentSignInFilters {

    private final AgentConnectionService connections;
    private final AgentGrantService grants;
    private final AgentGrantEndingService endings;
    private final AgentClientService clients;
    private final AgentAddresses addresses;
    private final GuardianProperties guardian;
    private final Clock clock;

    // In this order, the program is known before it gets or ends a token.
    public List<Filter> create() {
        OAuth2AuthorizationService authorizations =
                new AgentAuthorizations(connections, grants, endings, clients, clock);
        AuthenticationManager programs = new ProviderManager(
                new AgentClientProvider(),
                new PublicClientAuthenticationProvider(new AgentClients.Known(), authorizations));
        OAuth2ClientAuthenticationFilter program = new OAuth2ClientAuthenticationFilter(
                programs,
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, ApiPaths.AGENT_SIGN_IN + "/*"));
        program.setAuthenticationConverter(new AgentClientConverter(addresses.server()));
        AgentTokenGenerator tokens = new AgentTokenGenerator(clock);
        AuthenticationManager answers = new ProviderManager(
                new OAuth2AuthorizationCodeAuthenticationProvider(authorizations, tokens),
                new OAuth2RefreshTokenAuthenticationProvider(authorizations, tokens),
                new OAuth2TokenRevocationAuthenticationProvider(authorizations));
        return List.of(
                question(authorizations),
                program,
                new OAuth2TokenEndpointFilter(answers, ApiPaths.AGENT_TOKEN),
                new OAuth2TokenRevocationEndpointFilter(answers, ApiPaths.AGENT_REVOKE));
    }

    private Filter question(OAuth2AuthorizationService authorizations) {
        OAuth2AuthorizationCodeRequestAuthenticationProvider provider =
                new OAuth2AuthorizationCodeRequestAuthenticationProvider(
                        new AgentClients(clients), authorizations, new InMemoryOAuth2AuthorizationConsentService());
        provider.setAuthenticationValidator(new AgentRequestValidator(clients, addresses.server()));
        OAuth2AuthorizationEndpointFilter filter =
                new OAuth2AuthorizationEndpointFilter(new ProviderManager(provider), ApiPaths.AGENT_AUTHORIZE);
        AgentSignInPages pages = new AgentSignInPages(guardian);
        filter.setAuthenticationSuccessHandler(pages);
        filter.setAuthenticationFailureHandler(pages);
        return filter;
    }
}
