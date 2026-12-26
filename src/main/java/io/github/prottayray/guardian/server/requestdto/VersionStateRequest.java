package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VersionStateRequest(
        @NotNull UUID flowVersionId,

        @Schema(
                description = "Why the instance cannot use the version. Null when it can. NOT_LOADED, RULE_UNKNOWN, "
                        + "EXPRESSION_INVALID or VERSION_INVALID, and a later SDK can have others",
                example = "RULE_UNKNOWN")
        @Pattern(regexp = "[A-Z][A-Z_]{0,63}") @Nullable String problem,

        @Schema(description = "Stages of the calling service that certainly fit no handler of the application")
        @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull UUID> unhandledStageKeys,

        @Schema(
                description =
                        "Stages of the calling service whose matcher was true for a request since the last report")
        @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull UUID> matchedStageKeys) {

    public VersionStateRequest {
        unhandledStageKeys = Objects.requireNonNullElse(unhandledStageKeys, List.of());
        matchedStageKeys = Objects.requireNonNullElse(matchedStageKeys, List.of());
    }
}
