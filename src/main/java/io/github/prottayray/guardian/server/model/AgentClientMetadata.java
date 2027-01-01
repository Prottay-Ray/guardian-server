package io.github.prottayray.guardian.server.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;

// How a program describes itself, in the words of RFC 7591.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AgentClientMetadata(
        @JsonProperty("client_id") @Nullable String clientId,
        @JsonProperty("client_name") @Nullable String clientName,
        @JsonProperty("redirect_uris") @Nullable List<? extends @Nullable String> redirectUris,

        @JsonProperty("token_endpoint_auth_method") @Nullable String authenticationMethod,

        @JsonProperty("grant_types") @Nullable List<String> grantTypes,
        @JsonProperty("response_types") @Nullable List<String> responseTypes) {

    public static final String WITHOUT_SECRET = "none";

    public static AgentClientMetadata registered(String clientId, AgentClient client) {
        return new AgentClientMetadata(
                clientId,
                client.name(),
                client.redirectUris(),
                WITHOUT_SECRET,
                List.of("authorization_code", "refresh_token"),
                List.of("code"));
    }
}
