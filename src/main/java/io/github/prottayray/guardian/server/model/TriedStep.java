package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.BlockedReason;
import io.github.prottayray.guardian.server.enums.TrialOutcome;
import io.github.prottayray.guardian.server.enums.TrialRule;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
public record TriedStep(
        TrialOutcome outcome,
        @Nullable UUID stageKey,

        @Schema(
                description = "The code that a blocked request is answered with. After a lookup it is always "
                        + "FLOW_RUN_NOT_FOUND, so that nobody can try out values, and the rule says what really failed")
        @Nullable BlockedReason blockedReason,

        @Schema(
                description =
                        "What failed. For CANNOT_TRY, the setting of the stage that is missing, or has a " + "mistake")
        @Nullable TrialRule rule,

        @Schema(description = "There was a run, but its time was over")
        boolean runExpired,

        @Schema(
                description = "The matchers that came closest: those that failed, those that matched, and then the "
                        + "others by the number of conditions that are true")
        List<MatcherEvaluation> matchers,

        @Schema(description = "Null when Guardian did not search for a run, for example because the cookie had it")
        @Nullable TriedLookup lookup,

        @Nullable Evaluation requestCheck,
        @Nullable Evaluation responseCheck,
        SeenRequest request,

        @Schema(description = "Null when the request did not reach the application") @Nullable SeenResponse response,

        @Schema(description = "Null when there is no run") @Nullable TriedRun runAfter,

        @Schema(description = "What the stage does not keep, because it is not in its contextWhitelist")
        List<String> removedFromContext) {

    @Override
    public String toString() {
        return "TriedStep[" + outcome + "]";
    }
}
