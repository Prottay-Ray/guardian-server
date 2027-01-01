package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.AgentScopes;
import io.github.prottayray.guardian.server.model.AgentCode;
import io.github.prottayray.guardian.server.model.AgentConsent;
import io.github.prottayray.guardian.server.model.AgentGrant;
import io.github.prottayray.guardian.server.model.AgentSignIn;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

/*
 * Shows Spring Security what Guardian knows about a code or a token. The tokens themselves are not stored, so those in
 * here that nobody sent are placeholders.
 */
final class AgentAuthorizationFactory {

    // Nobody has to be signed in for the requests of a program. The person comes in with their consent.
    static final Authentication PROGRAM = new PreAuthenticatedAuthenticationToken("program", "", List.of());
    // When everything ends that the person agreed to.
    static final String END = "guardian.end";
    static final String GRANT = "guardian.grant";
    static final String ENDED_BY_PROGRAM = "guardian.endedByProgram";

    private static final String UNKNOWN = "unknown";

    private AgentAuthorizationFactory() {}

    // For an attribute that the methods below always set.
    static <T> T require(OAuth2Authorization authorization, String attribute) {
        return Objects.requireNonNull(authorization.<T>getAttribute(attribute));
    }

    static OAuth2Authorization ofCode(String value, AgentCode code, Instant now) {
        AgentConsent consent = code.consent();
        AgentSignIn signIn = consent.signIn();
        OAuth2Authorization.Builder authorization = start(
                        AgentClients.Known.idOf(signIn.clientId()), consent.readOnly())
                .attribute(END, now.plusMillis(consent.lifetimeMs()))
                .attribute(OAuth2AuthorizationRequest.class.getName(), toRequest(signIn))
                .token(
                        new OAuth2AuthorizationCode(value, Instant.EPOCH, Instant.ofEpochMilli(consent.expiresAtMs())),
                        metadata -> metadata.put(OAuth2Authorization.Token.INVALIDATED_METADATA_NAME, code.isUsed()));
        if (code.isUsed()) {
            // Spring Security ends the token of a code that comes twice, but only when there is one.
            authorization.accessToken(accessToken(UNKNOWN, consent.readOnly(), now));
        }
        return authorization.build();
    }

    static OAuth2Authorization ofRefreshToken(String value, AgentGrant grant, Instant now) {
        return ofGrant(UNKNOWN, grant, now)
                .refreshToken(new OAuth2RefreshToken(value, now, grant.expiresAt()))
                .build();
    }

    // Either of the two tokens. For Spring Security, it is always the first one.
    static OAuth2Authorization ofTokenToEnd(String value, AgentGrant grant, Instant now) {
        return ofGrant(value, grant, now).attribute(ENDED_BY_PROGRAM, true).build();
    }

    private static OAuth2Authorization.Builder ofGrant(String accessToken, AgentGrant grant, Instant now) {
        return start(grant.clientIdHash(), grant.readOnly())
                .attribute(GRANT, grant)
                .attribute(END, grant.expiresAt())
                .accessToken(accessToken(accessToken, grant.readOnly(), now));
    }

    private static OAuth2Authorization.Builder start(String clientIdHash, boolean readOnly) {
        return OAuth2Authorization.withRegisteredClient(AgentClients.build(clientIdHash, UNKNOWN, AgentClients.NOWHERE))
                .principalName(PROGRAM.getName())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(scopes(readOnly))
                .attribute(Principal.class.getName(), PROGRAM);
    }

    private static OAuth2AuthorizationRequest toRequest(AgentSignIn signIn) {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(UNKNOWN)
                .clientId(signIn.clientId())
                .redirectUri(signIn.redirectUri())
                .additionalParameters(Map.of(
                        PkceParameterNames.CODE_CHALLENGE,
                        signIn.codeChallenge(),
                        PkceParameterNames.CODE_CHALLENGE_METHOD,
                        "S256"))
                .build();
    }

    private static OAuth2AccessToken accessToken(String value, boolean readOnly, Instant now) {
        return new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, value, now, now.plusSeconds(1), scopes(readOnly));
    }

    private static Set<String> scopes(boolean readOnly) {
        return readOnly ? Set.of(AgentScopes.READ) : Set.of(AgentScopes.READ, AgentScopes.WRITE);
    }
}
