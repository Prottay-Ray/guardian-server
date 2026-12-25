package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AgentOptionsResponse(
        @Schema(description = "Whether the deployment lets coding agents connect")
        boolean enabled,

        @Schema(description = "The address of the MCP server, for the configuration of the agent")
        String url) {}
