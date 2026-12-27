package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.TriedRun;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A run after its last stage that was done. Times are in milliseconds since the first step.
record RunState(
        int id,
        UUID stageKey,
        long stageCount,
        StoragePolicy storage,
        long startedAt,
        long doneAt,
        long expiresAt,
        @Nullable Long cookieStayEndsAt,
        Map<String, Object> context,
        boolean hasEnded) {

    // The ID of a run that KnownRuns does not have yet.
    static final int NEW = 0;

    boolean isInCookie() {
        return storage == StoragePolicy.CLIENT;
    }

    RunState withId(int newId) {
        return new RunState(
                newId, stageKey, stageCount, storage, startedAt, doneAt, expiresAt, cookieStayEndsAt, context, false);
    }

    RunState ended() {
        return new RunState(
                id, stageKey, stageCount, storage, startedAt, doneAt, expiresAt, cookieStayEndsAt, Map.of(), true);
    }

    boolean isAlive(long now) {
        return !hasEnded && !isExpired(now);
    }

    // Generous wherever the run is, because this is no rule of order.
    boolean isExpired(long now) {
        return now > endsAt() + Limits.CLOCK_TOLERANCE_MS;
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
