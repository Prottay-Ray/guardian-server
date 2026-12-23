package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import java.util.UUID;

// An editing session without its graph, which can be large.
public record EditorSessionSummary(
        UUID id, FlowTarget flow, EditedVersion base, Instant createdAt, Instant expiresAt) {}
