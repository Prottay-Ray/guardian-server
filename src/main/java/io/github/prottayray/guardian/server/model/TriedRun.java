package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import java.util.UUID;

public record TriedRun(
        UUID stageKey,

        @Schema(description = "How often the stage was done in a row")
        long stageCount,

        StoragePolicy storagePolicy,

        @Schema(description = "Can be less than the TTL of the stage, because a run has other limits too")
        long expiresAfterMs,

        Map<String, Object> context) {

    @Override
    public String toString() {
        return "TriedRun[stageKey=" + stageKey + "]";
    }
}
