package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.constant.AgentScopes;
import io.github.prottayray.guardian.server.model.AgentClient;
import io.github.prottayray.guardian.server.service.AgentClientService;
import io.github.prottayray.guardian.server.util.Hashing;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

/*
 * Programs that ask to connect, in the form that Spring Security needs. The ID of each contains its description, which
 * AgentAuthorizations stores with the request.
 */
@RequiredArgsConstructor
public class AgentClients implements RegisteredClientRepository {

    static final List<String> NOWHERE = List.of("http://127.0.0.1/");

    private final AgentClientService clients;

    /*
     * Until a program has a code, its description counts. Afterwards only its ID does, which has to be the same again.
     * So a token can be renewed while the host of the description does not answer.
     */
    public static final class Known implements RegisteredClientRepository {

        @Override
        public RegisteredClient findByClientId(String clientId) {
            return build(idOf(clientId), clientId, NOWHERE);
        }

        static String idOf(String clientId) {
            return Hashing.sha256Hex(clientId);
        }

        @Override
        public @Nullable RegisteredClient findById(String id) {
            return null;
        }

        @Override
        public void save(RegisteredClient registeredClient) {
            throw new UnsupportedOperationException();
        }
    }

    // Throws AgentSignInException, which says more than null.
    @Override
    public RegisteredClient findByClientId(String clientId) {
        AgentClient client = clients.find(clientId);
        return build(clients.encode(client), clientId, client.redirectUris());
    }

    @Override
    public @Nullable RegisteredClient findById(String id) {
        return null;
    }

    @Override
    public void save(RegisteredClient registeredClient) {
        throw new UnsupportedOperationException();
    }

    static RegisteredClient build(String id, String clientId, List<String> redirectUris) {
        return RegisteredClient.withId(id)
                .clientId(clientId)
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(all -> all.addAll(redirectUris))
                .scope(AgentScopes.READ)
                .scope(AgentScopes.WRITE)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder().reuseRefreshTokens(false).build())
                .build();
    }
}
