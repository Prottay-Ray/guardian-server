package io.github.prottayray.guardian.server.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Schema(description = "Begins with a run that did this stage once, a moment ago")
public record TrialStart(
        @NotNull UUID stageKey,

        @Schema(description = "What the run has in its context")
        Map<String, @Nullable Object> context) {

    public TrialStart {
        context = Objects.requireNonNullElse(context, Map.of());
    }

    @Override
    public String toString() {
        return "TrialStart[stageKey=" + stageKey + "]";
    }
}
