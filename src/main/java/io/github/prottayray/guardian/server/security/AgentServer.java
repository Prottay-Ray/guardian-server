package io.github.prottayray.guardian.server.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContext;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;

/*
 * This server, as Spring Security needs to know it while it answers a program. Its address comes from the configuration
 * and never from the request.
 */
@RequiredArgsConstructor
public class AgentServer implements AuthorizationServerContext {

    private final String address;
    private final AuthorizationServerSettings settings;

    public static AgentServer at(String address) {
        return new AgentServer(
                address, AuthorizationServerSettings.builder().issuer(address).build());
    }

    public void enter() {
        AuthorizationServerContextHolder.setContext(this);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(AgentAuthorizationFactory.PROGRAM);
        SecurityContextHolder.setContext(context);
    }

    public static void leave() {
        AuthorizationServerContextHolder.resetContext();
    }

    @Override
    public String getIssuer() {
        return address;
    }

    @Override
    public AuthorizationServerSettings getAuthorizationServerSettings() {
        return settings;
    }
}
