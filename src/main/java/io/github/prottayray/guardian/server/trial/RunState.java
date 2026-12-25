package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.TriedRun;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A run after its last stage that was done. Times are in milliseconds since the first step.
record RunState(
        UUID stageKey,
        long stageCount,
        StoragePolicy storage,
        long startedAt,
        long doneAt,
        long expiresAt,
        @Nullable Long cookieStayEndsAt,
        Map<String, Object> context) {

    // The clocks of two instances can differ a little, so the SDK allows this much.
    static final long CLOCK_TOLERANCE_MS = 5000;

    boolean isExpired(long now) {
        return now > endsAt() + CLOCK_TOLERANCE_MS;
    }

    TriedRun at(long now) {
        return new TriedRun(stageKey, stageCount, storage, Math.max(0, endsAt() - now), context);
    }

    private long endsAt() {
        return cookieStayEndsAt == null ? expiresAt : Math.min(expiresAt, cookieStayEndsAt);
    }

    @Override
    public String toString() {
        return "RunState[stageKey=" + stageKey + "]";
    }
}
