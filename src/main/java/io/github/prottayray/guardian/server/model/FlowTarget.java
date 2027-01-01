package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

// The ID is null until a new flow is saved for the first time.
public record FlowTarget(
        @Nullable Long id,
        Long projectId,
        String name,
        @Nullable String description) {

    public FlowTarget inProject(long newProjectId) {
        return new FlowTarget(id, newProjectId, name, description);
    }

    public FlowTarget savedAs(long newId) {
        return new FlowTarget(newId, projectId, name, description);
    }
}
