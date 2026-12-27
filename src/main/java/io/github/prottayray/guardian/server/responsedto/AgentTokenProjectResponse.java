package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A project that a token was created for. The agent reaches it as long as the person does")
public record AgentTokenProjectResponse(
        long id,

        @Schema(description = "Null when the caller cannot see the project any more") @Nullable String name) {}
