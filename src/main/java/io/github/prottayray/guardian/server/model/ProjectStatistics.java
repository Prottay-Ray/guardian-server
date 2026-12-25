package io.github.prottayray.guardian.server.model;

import java.time.Instant;

public record ProjectStatistics(
        long projectId, long flowCount, long serviceCount, long memberCount, Instant lastActivityAt) {}
