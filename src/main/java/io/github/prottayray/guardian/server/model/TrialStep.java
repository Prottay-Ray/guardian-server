package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record TrialStep(
        @Schema(description = "Time since the step before. 0 when it is left out") @Min(0) @Max(2 * Limits.RUN_MS) Long afterMs,

        @Schema(description = "Which service gets the request. Found by the server when it is left out") @Nullable Long serviceId,

        @Schema(description = "Whether a browser sent it. true when it is left out")
        Boolean sendsCookie,

        @NotNull @Valid TrialRequest request,

        @Schema(description = "Status 200 without a body when it is left out") @Valid TrialAnswer response,

        @Schema(description = "What the application stores in the context while it handles the request")
        Map<String, @Nullable Object> stores) {

    public TrialStep {
        afterMs = Objects.requireNonNullElse(afterMs, 0L);
        sendsCookie = Objects.requireNonNullElse(sendsCookie, true);
        response = Objects.requireNonNullElse(response, new TrialAnswer(TrialAnswer.OK, List.of(), ""));
        stores = Objects.requireNonNullElse(stores, Map.of());
    }

    @Override
    public String toString() {
        return "TrialStep[hidden]";
    }
}
