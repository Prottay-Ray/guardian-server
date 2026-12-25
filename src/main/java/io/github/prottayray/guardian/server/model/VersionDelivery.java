package io.github.prottayray.guardian.server.model;

import java.time.Instant;

// Since when an audience can load a version.
public record VersionDelivery(String audienceId, Instant deliveredSince) {}
