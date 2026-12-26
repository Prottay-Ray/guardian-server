package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AgentConnectionAnswerResponse(
        @Schema(
                description = "Send the browser there at once. The address contains a code that works for a minute, so "
                        + "do not show, store or log it")
        String redirectTo) {

    @Override
    public String toString() {
        return "AgentConnectionAnswerResponse[hidden]";
    }
}
