package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.AgentScopes;
import io.github.prottayray.guardian.server.model.AgentCode;
import io.github.prottayray.guardian.server.model.AgentGrant;
import io.github.prottayray.guardian.server.model.AgentRefreshSecret;
import io.github.prottayray.guardian.server.model.AgentSecret;
import io.github.prottayray.guardian.server.model.AgentSignIn;
import io.github.prottayray.guardian.server.service.AgentClientService;
import io.github.prottayray.guardian.server.service.AgentConnectionService;
import io.github.prottayray.guardian.server.service.AgentGrantEndingService;
import io.github.prottayray.guardian.server.service.AgentGrantService;
import java.time.Clock;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;

/*
 * Translates between what Spring Security keeps of a sign-in, and what Guardian does: requests and codes in Redis,
 * tokens in PostgreSQL, and only hashes of all of them.
 */
@RequiredArgsConstructor
public class AgentAuthorizations implements OAuth2AuthorizationService {

    private final AgentConnectionService connections;
    private final AgentGrantService grants;
    private final AgentGrantEndingService endings;
    private final AgentClientService clients;
    private final Clock clock;

    // Spring Security has one method for everything that can happen, so this finds out what did.
    @Override
    public void save(OAuth2Authorization authorization) {
        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        OAuth2Authorization.Token<OAuth2AccessToken> access = authorization.getAccessToken();
        if (access != null && access.isInvalidated()) {
            finish(authorization, code);
        } else if (code == null) {
            renew(authorization, access.getToken());
        } else if (access != null) {
            grants.issue(
                    code.getToken().getTokenValue(),
                    new AgentSecret(access.getToken().getTokenValue()),
                    access.getToken().getExpiresAt(),
                    refreshSecretOf(authorization));
        } else if (code.isInvalidated()) {
            grants.refuse(code.getToken().getTokenValue());
        } else {
            ask(authorization, code.getToken().getTokenValue());
        }
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        throw new UnsupportedOperationException();
    }

    @Override
    public @Nullable OAuth2Authorization findById(String id) {
        return null;
    }

    // Without a type, a program wants to end the token.
    @Override
    public @Nullable OAuth2Authorization findByToken(String token, @Nullable OAuth2TokenType type) {
        if (type == null) {
            return grants.findBySecret(token)
                    .map(grant -> AgentAuthorizationFactory.ofTokenToEnd(token, grant, clock.instant()))
                    .orElse(null);
        }
        if (OAuth2TokenType.REFRESH_TOKEN.equals(type)) {
            return AgentRefreshSecret.parse(token)
                    .flatMap(grants::findRenewable)
                    .map(grant -> AgentAuthorizationFactory.ofRefreshToken(token, grant, clock.instant()))
                    .orElse(null);
        }
        return OAuth2ParameterNames.CODE.equals(type.getValue())
                ? connections
                        .findCode(token)
                        .map(code -> AgentAuthorizationFactory.ofCode(token, code, clock.instant()))
                        .orElse(null)
                : null;
    }

    private void ask(OAuth2Authorization authorization, String id) {
        OAuth2AuthorizationRequest request = authorization.getAttribute(OAuth2AuthorizationRequest.class.getName());
        connections.ask(
                id,
                new AgentSignIn(
                        clients.parse(authorization.getRegisteredClientId()),
                        request.getClientId(),
                        request.getRedirectUri(),
                        request.getState(),
                        (String) request.getAdditionalParameters().get(PkceParameterNames.CODE_CHALLENGE),
                        Set.of(AgentScopes.READ).equals(request.getScopes())));
    }

    private void renew(OAuth2Authorization authorization, OAuth2AccessToken access) {
        // A program can ask for less than it was allowed. Then the token would do more than the answer says.
        if (!access.getScopes().equals(authorization.getAuthorizedScopes())) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_SCOPE);
        }
        grants.renew(
                authorization.getAttribute(AgentAuthorizationFactory.GRANT),
                new AgentSecret(access.getTokenValue()),
                access.getExpiresAt(),
                refreshSecretOf(authorization));
    }

    private void finish(
            OAuth2Authorization authorization, OAuth2Authorization.@Nullable Token<OAuth2AuthorizationCode> code) {
        if (code != null) {
            connections
                    .findCode(code.getToken().getTokenValue())
                    .map(AgentCode::tokenId)
                    .ifPresent(endings::endStolen);
            return;
        }
        AgentGrant grant = authorization.getAttribute(AgentAuthorizationFactory.GRANT);
        if (authorization.getAttribute(AgentAuthorizationFactory.ENDED_BY_PROGRAM) == null) {
            endings.endStolen(grant.tokenId());
        } else {
            endings.endByProgram(grant.tokenId());
        }
    }

    private static AgentRefreshSecret refreshSecretOf(OAuth2Authorization authorization) {
        return AgentRefreshSecret.parse(
                        authorization.getRefreshToken().getToken().getTokenValue())
                .orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.SERVER_ERROR));
    }
}
