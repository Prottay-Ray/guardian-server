package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.FlowGraph;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record EditorSessionResponse(
        UUID id,
        long projectId,
        @Nullable Long flowId,
        String flowName,
        @Nullable String flowDescription,
        @Nullable Long baseVersionId,
        @Nullable Long baseRevision,
        long editRevision,
        boolean stale,
        FlowGraph graph,
        Instant createdAt,
        Instant expiresAt) {}
