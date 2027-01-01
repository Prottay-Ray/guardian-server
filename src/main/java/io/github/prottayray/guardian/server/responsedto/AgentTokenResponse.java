package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.AgentTokenStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record AgentTokenResponse(
        long id,
        String name,

        @Schema(description = "The person the agent acts for")
        long userId,

        String userName,
        AgentTokenStatus status,
        boolean readOnly,

        @Schema(description = "Whether the agent can read the audit log, as far as its projects and flows go")
        boolean readsAuditLog,

        @Schema(
                description =
                        "Whether the agent reaches everything that the person can see, also later. Otherwise only "
                                + "what is in projects and flows, and nothing when both are empty")
        boolean allFlows,

        List<AgentTokenProjectResponse> projects,

        @Schema(description = "Single flows, also when their project is not in projects")
        List<AgentTokenFlowResponse> flows,

        @Schema(
                description =
                        "Whether the person agreed in the browser. Otherwise they created the token in the console")
        boolean browserSignIn,

        @Schema(description = "What the program calls itself, which nobody checked. Null when it said nothing")
        @Nullable String clientName,

        Instant createdAt,
        Instant expiresAt,
        @Schema(description = "To the minute") @Nullable Instant lastUsedAt,
        @Nullable String lastUsedAddress,
        @Nullable Instant revokedAt,
        @Nullable Long revokedBy,
        @Nullable String revokedByName) {}
