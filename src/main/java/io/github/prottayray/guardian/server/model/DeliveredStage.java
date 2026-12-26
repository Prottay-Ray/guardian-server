package io.github.prottayray.guardian.server.model;

import java.util.UUID;

// A stage with the IDs by which an SDK names it.
public record DeliveredStage(UUID versionId, long flowId, UUID stageKey) {}
