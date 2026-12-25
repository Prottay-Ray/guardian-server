package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import java.util.Map;
import java.util.UUID;

// Limits what one call can ask of the server, however many stages and steps it has.
final class WorkBudget {

    // With the largest flow, a call that uses all of it takes about two seconds, most of them to compile expressions.
    private static final long MAX_PER_CALL = 20_000_000;

    // Programs of regular expressions stay in memory until the call ends, about 100 bytes for each step.
    private static final long MOST_PATTERN_STEPS = 500_000;

    private long spent;
    private long patternSteps;

    void spend(long work, UUID stageKey) {
        spent += work;
        require(spent <= MAX_PER_CALL, stageKey);
    }

    void keepPatterns(long steps, UUID stageKey) {
        patternSteps += steps;
        require(patternSteps <= MOST_PATTERN_STEPS, stageKey);
    }

    private static void require(boolean isWithinLimit, UUID stageKey) {
        if (!isWithinLimit) {
            throw new ApiException(
                    ErrorCode.TOO_MUCH_WORK,
                    "The expressions need too much work for these requests. Try fewer steps, or shorter values",
                    Map.of("stageKey", stageKey));
        }
    }
}
