package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A flow that a token was created for. The agent reaches it as long as the person does")
public record AgentTokenFlowResponse(
        long id,

        @Schema(description = "Null when the caller cannot see the flow any more") @Nullable String name,

        @Schema(description = "Where the flow is now. Null when the caller cannot see the flow any more") @Nullable ProjectSummaryResponse project) {}
