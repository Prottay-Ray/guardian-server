package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import java.util.Set;
import org.jspecify.annotations.Nullable;

// What a coding agent may do at most, whatever the person it acts for may do. Without project IDs, it reaches all
// projects of the person.
public record AgentAccess(
        long tokenId, boolean readOnly, @Nullable Set<Long> projectIds) {

    public AccessLevel limit(AccessLevel level) {
        AccessLevel highest = readOnly ? AccessLevel.VIEWER : AccessLevel.EDITOR;
        return level.includes(highest) ? highest : level;
    }

    public boolean covers(long projectId) {
        return projectIds == null || projectIds.contains(projectId);
    }
}
