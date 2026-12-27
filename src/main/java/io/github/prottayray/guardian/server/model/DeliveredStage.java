package io.github.prottayray.guardian.server.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A stage with the IDs by which an SDK names it, and what decides which requests it gets.
public record DeliveredStage(
        UUID versionId,
        long flowId,
        UUID stageKey,
        long serviceId,
        @Nullable String requestMatcher) {}
