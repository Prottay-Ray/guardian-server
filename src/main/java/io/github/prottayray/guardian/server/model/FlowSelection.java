package io.github.prottayray.guardian.server.model;

import java.util.Set;

// The projects and single flows that a person chose for a coding agent. Empty when all of them were deleted since.
public record FlowSelection(Set<Long> projectIds, Set<Long> flowIds) {

    public FlowSelection {
        projectIds = Set.copyOf(projectIds);
        flowIds = Set.copyOf(flowIds);
    }

    public boolean hasProject(long projectId) {
        return projectIds.contains(projectId);
    }

    // A flow that was chosen itself stays covered when it moves to another project.
    public boolean covers(long flowId, long projectId) {
        return flowIds.contains(flowId) || hasProject(projectId);
    }
}
