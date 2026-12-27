package io.github.prottayray.guardian.server.model;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/*
 * A running copy of a service, as of its last request. The snapshot is the configuration that it uses, and null until
 * it has one.
 */
public record SdkInstance(
        String id,
        @Nullable String audienceId,
        String address,
        long credentialId,
        @Nullable String sdkName,
        @Nullable String sdkVersion,
        @Nullable String snapshotId,
        Instant lastSeenAt) {

    // An SDK asks at least every 30 seconds, so three requests are missing.
    private static final Duration CONNECTED = Duration.ofSeconds(90);

    public boolean isConnected(Instant now) {
        return lastSeenAt.isAfter(now.minus(CONNECTED));
    }

    public boolean wasLostBetween(Instant from, Instant to) {
        return isConnected(from) && !isConnected(to);
    }

    // Whoever listens for less long can miss an instance that is there.
    public static boolean areAllKnown(Instant listeningSince, Instant now) {
        return !listeningSince.isAfter(now.minus(CONNECTED));
    }
}
