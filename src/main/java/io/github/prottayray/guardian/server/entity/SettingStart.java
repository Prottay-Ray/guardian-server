package io.github.prottayray.guardian.server.entity;

import jakarta.persistence.Embeddable;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/*
 * When the version of a setting started, and since when it waits, or waited, for the connected instances. The entry of
 * the history is the one with which the wait began: cancelling goes back to the state before it.
 */
@Embeddable
public record SettingStart(
        @Nullable Instant startedAt,
        Instant waitingSince,
        @Nullable Long waitingPublicationId) {

    private static final Duration LATE = Duration.ofMinutes(5);

    boolean isWaiting() {
        return startedAt == null;
    }

    // Then people look at what is missing, instead of waiting any longer.
    public boolean isLate(Instant now) {
        return isWaiting() && waitingSince.isBefore(now.minus(LATE));
    }

    SettingStart started(Instant now) {
        return new SettingStart(now, waitingSince, null);
    }

    // Only the first change counts while the setting goes on waiting, because nothing after it ever started.
    SettingStart beganWith(long publicationId) {
        return isWaiting() && waitingPublicationId == null ? new SettingStart(null, waitingSince, publicationId) : this;
    }

    SettingStart cancelled() {
        return new SettingStart(startedAt, waitingSince, null);
    }

    // Another version waits now, or none.
    SettingStart plannedAnew(@Nullable Instant newStart, Instant newWait) {
        return new SettingStart(newStart, newWait, newStart == null ? waitingPublicationId : null);
    }
}
