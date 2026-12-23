package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EntityStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record FlowResponse(
        long id,
        String name,
        @Nullable String description,
        EntityStatus status,
        @Nullable Long publishedVersionId,
        @Nullable Integer publishedVersion,
        VersionSummaryResponse newestVersion,
        @Nullable Long publishedBy,
        @Nullable String publishedByName,
        @Nullable Instant publishedAt,
        Instant createdAt,
        Instant modifiedAt) {}
