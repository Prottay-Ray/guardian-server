package io.github.prottayray.guardian.server.config;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.filter.ConsoleNetworkFilter;
import io.github.prottayray.guardian.server.filter.SessionValidationFilter;
import io.github.prottayray.guardian.server.properties.NetworkProperties;
import io.github.prottayray.guardian.server.security.NoAuthorizedClients;
import io.github.prottayray.guardian.server.security.ProblemResponseWriter;
import io.github.prottayray.guardian.server.security.SsoFailureHandler;
import io.github.prottayray.guardian.server.security.SsoProvider;
import io.github.prottayray.guardian.server.security.SsoRequestResolver;
import io.github.prottayray.guardian.server.security.SsoRequests;
import io.github.prottayray.guardian.server.security.SsoStartFailures;
import io.github.prottayray.guardian.server.security.SsoSuccessHandler;
import io.github.prottayray.guardian.server.security.SsoTokenDecoder;
import io.github.prottayray.guardian.server.security.SsoUserService;
import io.github.prottayray.guardian.server.service.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.client.OAuth2LoginConfigurer;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.web.SecurityFilterChain;

/*
 * Single sign-on has its own addresses, which a browser or the provider opens. So there is no CSRF token: for the way
 * back, the state in the session does the same, and the provider signs what it sends.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("guardian.sso.enabled")
@RequiredArgsConstructor
public class SsoSecurityConfig {

    private final SsoProvider provider;
    private final SsoRequestResolver requests;
    private final SsoUserService users;
    private final SsoSuccessHandler successHandler;
    private final SsoFailureHandler failureHandler;
    private final SessionService sessionService;
    private final NetworkProperties networks;
    private final ProblemResponseWriter problemWriter;

    @Bean
    JwtDecoderFactory<ClientRegistration> idTokenDecoders(SsoTokenDecoder tokens) {
        return registration -> tokens.idTokens();
    }

    @Bean
    @Order(1)
    SecurityFilterChain ssoSecurity(HttpSecurity http) {
        return http.securityMatcher(ApiPaths.SSO, ApiPaths.SSO + "/**")
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(RequestCacheConfigurer::disable)
                .authorizeHttpRequests(all -> all.anyRequest().permitAll())
                .oauth2Login(this::configure)
                .addFilterBefore(
                        new ConsoleNetworkFilter(networks.consoleNetworks(), problemWriter),
                        OAuth2AuthorizationRequestRedirectFilter.class)
                .addFilterBefore(
                        new SessionValidationFilter(sessionService), OAuth2AuthorizationRequestRedirectFilter.class)
                .build();
    }

    private void configure(OAuth2LoginConfigurer<HttpSecurity> login) {
        login.clientRegistrationRepository(id -> provider.registration())
                .authorizedClientRepository(new NoAuthorizedClients())
                .loginPage(ApiPaths.SSO)
                .loginProcessingUrl(ApiPaths.SSO_CALLBACK)
                .authorizationEndpoint(start -> start.authorizationRequestResolver(requests))
                .redirectionEndpoint(back -> back.baseUri(ApiPaths.SSO_CALLBACK))
                .tokenEndpoint(token -> token.accessTokenResponseClient(SsoRequests.tokens()))
                .userInfoEndpoint(info -> info.oidcUserService(users))
                .successHandler(successHandler)
                .failureHandler(failureHandler)
                .withObjectPostProcessor(new SsoStartFailures(failureHandler));
    }
}
