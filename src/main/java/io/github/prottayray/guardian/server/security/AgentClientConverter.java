package io.github.prottayray.guardian.server.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.web.authentication.PublicClientAuthenticationConverter;
import org.springframework.security.web.authentication.AuthenticationConverter;

/*
 * Programs have no secret. For a code, they prove with PKCE that they asked for it. For everything else, the token that
 * they send is the proof, which Spring Security does not support without this.
 */
@RequiredArgsConstructor
public class AgentClientConverter implements AuthenticationConverter {

    private static final String INVALID_TARGET = "invalid_target";

    private final AuthenticationConverter withCode = new PublicClientAuthenticationConverter();
    private final String resource;

    @Override
    public @Nullable Authentication convert(HttpServletRequest request) {
        String requested = request.getParameter(AgentRequestValidator.RESOURCE);
        if (requested != null && !AgentRequestValidator.isThisServer(requested, resource)) {
            throw new OAuth2AuthenticationException(INVALID_TARGET);
        }
        if (isForCode(request.getParameter(OAuth2ParameterNames.GRANT_TYPE))) {
            return withCode.convert(request);
        }
        String[] clientIds = request.getParameterValues(OAuth2ParameterNames.CLIENT_ID);
        if (clientIds == null || clientIds.length != 1 || clientIds[0].isBlank()) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_CLIENT);
        }
        return new OAuth2ClientAuthenticationToken(clientIds[0], ClientAuthenticationMethod.NONE, null, Map.of());
    }

    static boolean isForCode(@Nullable Object grantType) {
        return AuthorizationGrantType.AUTHORIZATION_CODE.getValue().equals(grantType);
    }
}
