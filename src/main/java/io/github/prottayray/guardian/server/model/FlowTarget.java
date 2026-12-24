package io.github.prottayray.guardian.server.model;

// The ID is null until a new flow is saved for the first time.
public record FlowTarget(Long id, Long projectId, String name, String description) {

    public FlowTarget inProject(long newProjectId) {
        return new FlowTarget(id, newProjectId, name, description);
    }

    public FlowTarget savedAs(long newId) {
        return new FlowTarget(newId, projectId, name, description);
    }
}
