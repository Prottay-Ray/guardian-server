package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

public record CreateAgentTokenRequest(
        @Schema(description = "Shown in the history of everything the agent does, for example Claude Code on my laptop")
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,

        @Schema(description = "30 when it is left out") @Min(1) @Max(Limits.MAX_AGENT_TOKEN_DAYS) Integer expiresInDays,

        @Schema(description = "All projects of the person when it is left out, also later ones")
        @Size(min = 1, max = Limits.PROJECTS_PER_AGENT_TOKEN) Set<@NotNull Long> projectIds,

        @Schema(description = "The agent can explain and check flows, but not save or publish anything")
        Boolean readOnly) {

    public CreateAgentTokenRequest {
        expiresInDays = Objects.requireNonNullElse(expiresInDays, Limits.DEFAULT_AGENT_TOKEN_DAYS);
        readOnly = Objects.requireNonNullElse(readOnly, false);
    }

    public Duration lifetime() {
        return Duration.ofDays(expiresInDays);
    }
}
