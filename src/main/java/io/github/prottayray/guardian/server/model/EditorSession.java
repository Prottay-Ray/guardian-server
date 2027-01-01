package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The base is null until a new flow is saved for the first time.
public record EditorSession(
        UUID id,
        long ownerId,
        FlowTarget flow,
        @Nullable EditedVersion base,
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
        return new EditorSession(
                id, ownerId, flow.savedAs(flowId), saved, editRevision, editRevision, graph, createdAt, newExpiry);
    }

    public EditorSession inProject(long projectId) {
        return new EditorSession(
                id, ownerId, flow.inProject(projectId), base, editRevision, savedRevision, graph, createdAt, expiresAt);
    }

    public EditorSessionSummary summary() {
        return new EditorSessionSummary(id, flow, base, editRevision != savedRevision, createdAt, expiresAt);
    }

    public VersionContent toContent(FlowVersionStatus status, @Nullable Long agentTokenId) {
        return new VersionContent(graph, status, id, editRevision, agentTokenId);
    }
}
