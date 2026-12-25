package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A coding agent that acted for a person")
public record AgentResponse(long tokenId, String name) {}
