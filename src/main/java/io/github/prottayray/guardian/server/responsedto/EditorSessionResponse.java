package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.FlowGraph;
import java.time.Instant;
import java.util.UUID;

public record EditorSessionResponse(
        UUID id,
        Long flowId,
        String flowName,
        String flowDescription,
        Long baseVersionId,
        Long baseRevision,
        long editRevision,
        boolean stale,
        FlowGraph graph,
        Instant createdAt,
        Instant expiresAt) {}
