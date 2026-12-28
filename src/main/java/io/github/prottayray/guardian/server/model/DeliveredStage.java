package io.github.prottayray.guardian.server.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DeliveredStage(
        UUID versionId,
        long flowId,
        UUID stageKey,
        long serviceId,
        @Nullable String requestMatcher) {}
