package io.github.prottayray.guardian.server.responsedto;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record EditorSessionSummaryResponse(
        UUID id,
        @Nullable Long flowId,
        String flowName,
        @Nullable Long baseVersionId,
        boolean stale,
        boolean hasUnsavedChanges,
        Instant createdAt,
        Instant expiresAt) {}
