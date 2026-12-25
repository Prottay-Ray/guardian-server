package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record IssuedAgentTokenResponse(
        AgentTokenResponse token,

        @Schema(description = "What the agent sends as its bearer token. Only returned here")
        String secret) {

    @Override
    public String toString() {
        return "IssuedAgentTokenResponse[tokenId=" + token.id() + "]";
    }
}
