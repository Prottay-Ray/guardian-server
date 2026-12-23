package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// The base is null until a new flow is saved for the first time.
public record EditorSession(
        UUID id,
        long ownerId,
        FlowTarget flow,
        EditedVersion base,
        long editRevision,
        Long savedRevision,
        FlowGraph graph,
        Instant createdAt,
        Instant expiresAt) {

    // Sessions stored before this field existed count as never saved.
    public EditorSession {
        savedRevision = Objects.requireNonNullElse(savedRevision, 0L);
    }

    public EditorSession withGraph(FlowGraph newGraph, Instant newExpiry) {
        return new EditorSession(
                id, ownerId, flow, base, editRevision + 1, savedRevision, newGraph, createdAt, newExpiry);
    }

    public EditorSession savedAs(long flowId, EditedVersion saved, Instant newExpiry) {
        FlowTarget savedFlow = new FlowTarget(flowId, flow.name(), flow.description());
        return new EditorSession(
                id, ownerId, savedFlow, saved, editRevision, editRevision, graph, createdAt, newExpiry);
    }

    public EditorSessionSummary summary() {
        return new EditorSessionSummary(id, flow, base, editRevision != savedRevision, createdAt, expiresAt);
    }

    public VersionContent toContent(FlowVersionStatus status) {
        return new VersionContent(graph, status, id, editRevision);
    }
}
