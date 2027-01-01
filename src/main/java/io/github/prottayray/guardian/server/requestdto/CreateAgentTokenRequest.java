package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.model.FlowSelection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record CreateAgentTokenRequest(
        @Schema(description = "Shown in the history of everything the agent does, for example Claude Code on my laptop")
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,

        @Schema(description = "30 when it is left out") @Min(1) @Max(Limits.MAX_AGENT_TOKEN_DAYS) Integer expiresInDays,

        @Schema(
                description =
                        "Projects that the agent reaches, with all of their flows. Without projectIds and flowIds, "
                                + "it reaches everything that the person can see, also later")
        @Size(min = 1, max = Limits.PROJECTS_PER_AGENT_TOKEN) @Nullable Set<@NotNull Long> projectIds,

        @Schema(description = "Single flows that the agent reaches, also when they move to another project")
        @Size(min = 1, max = Limits.FLOWS_PER_AGENT_TOKEN) @Nullable Set<@NotNull Long> flowIds,

        @Schema(description = "The agent can explain and check flows, but not save or publish anything")
        Boolean readOnly,

        @Schema(
                description =
                        "The agent can read the audit log, also when it is readOnly, and only what is about projectIds "
                                + "and flowIds when they are set. Only administrators can allow it")
        Boolean readsAuditLog) {

    public CreateAgentTokenRequest {
        expiresInDays = Objects.requireNonNullElse(expiresInDays, Limits.DEFAULT_AGENT_TOKEN_DAYS);
        readOnly = Objects.requireNonNullElse(readOnly, false);
        readsAuditLog = Objects.requireNonNullElse(readsAuditLog, false);
    }

    public Duration lifetime() {
        return Duration.ofDays(expiresInDays);
    }

    // Null when the agent reaches everything that the person does.
    public @Nullable FlowSelection selection() {
        return projectIds == null && flowIds == null
                ? null
                : new FlowSelection(
                        Objects.requireNonNullElse(projectIds, Set.of()),
                        Objects.requireNonNullElse(flowIds, Set.of()));
    }
}
