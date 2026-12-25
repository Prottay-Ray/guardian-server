package io.github.prottayray.guardian.server.model;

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
        Instant lastSeenAt) {}
