package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import java.util.Map;
import java.util.UUID;

// Limits what one call can ask of the server, however many stages and steps it has.
final class WorkBudget {

    // With the largest flow, a call that uses all of it takes about two seconds, most of them to compile expressions.
    private static final long MAX_PER_CALL = 20_000_000;

    private long spent;

    void spend(long work, UUID stageKey) {
        spent += work;
        if (spent > MAX_PER_CALL) {
            throw new ApiException(
                    ErrorCode.TOO_MUCH_WORK,
                    "The expressions need too much work for these requests. Try fewer steps, or shorter values",
                    Map.of("stageKey", stageKey));
        }
    }
}
