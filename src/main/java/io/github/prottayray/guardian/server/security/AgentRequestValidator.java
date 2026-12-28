package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.model.AgentClient;
import io.github.prottayray.guardian.server.service.AgentClientService;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator;

/*
 * What Spring Security does not check itself: an address with any port on the own computer also when it is written as
 * localhost, and that the token is for this server.
 */
@RequiredArgsConstructor
public class AgentRequestValidator implements Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> {

    public static final String RESOURCE = "resource";

    private final AgentClientService clients;
    private final String resource;

    @Override
    public void accept(OAuth2AuthorizationCodeRequestAuthenticationContext context) {
        OAuth2AuthorizationCodeRequestAuthenticationToken request = context.getAuthentication();
        AgentClient client = clients.parse(context.getRegisteredClient().getId());
        String redirectUri = request.getRedirectUri();
        if (redirectUri == null || !client.canReturnTo(redirectUri)) {
            throw new AgentSignInException(AgentSignInProblem.REDIRECT_NOT_ALLOWED);
        }
        Object requested = request.getAdditionalParameters().get(RESOURCE);
        if (requested != null && !isThisServer(requested, resource)) {
            throw new AgentSignInException(AgentSignInProblem.REQUEST_INVALID);
        }
        OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_SCOPE_VALIDATOR.accept(context);
    }

    // Some programs add a slash. An older one leaves the parameter out, and there is only this server anyway.
    static boolean isThisServer(Object requested, String resource) {
        return resource.equals(requested) || (resource + "/").equals(requested);
    }
}
