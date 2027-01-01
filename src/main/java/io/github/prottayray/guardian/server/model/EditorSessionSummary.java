package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record EditorSessionSummary(
        UUID id,
        FlowTarget flow,
        @Nullable EditedVersion base,
        Boolean hasUnsavedChanges,
        Instant createdAt,
        Instant expiresAt) {

    // Sessions stored before this field existed may hold unsaved changes.
    public EditorSessionSummary {
        hasUnsavedChanges = Objects.requireNonNullElse(hasUnsavedChanges, true);
    }
}
