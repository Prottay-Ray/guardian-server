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

        @Schema(description = "Whether the agent reaches all projects of the person. Otherwise only those in projects")
        boolean allProjects,

        List<ProjectSummaryResponse> projects,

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
