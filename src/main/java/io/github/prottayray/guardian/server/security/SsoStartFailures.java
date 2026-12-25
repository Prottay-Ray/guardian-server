package io.github.prottayray.guardian.server.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

// Without this, somebody who cannot even be sent to the provider would see an empty page.
@RequiredArgsConstructor
public class SsoStartFailures implements ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter> {

    private final AuthenticationFailureHandler handler;

    @Override
    public <T extends OAuth2AuthorizationRequestRedirectFilter> T postProcess(T filter) {
        filter.setAuthenticationFailureHandler(handler);
        return filter;
    }
}
