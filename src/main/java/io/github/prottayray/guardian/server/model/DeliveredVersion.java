package io.github.prottayray.guardian.server.model;

import java.time.Instant;

// A version that new runs no longer use, but that earlier ones can still need until the given time.
public record DeliveredVersion(
        long flowId,
        String flowName,
        int version,
        long environmentId,
        String environmentName,
        Instant deliveredUntil) {}
