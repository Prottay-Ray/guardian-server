package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import org.jspecify.annotations.Nullable;

// What a coding agent may do at most, whatever the person it acts for may do. Without a selection, it reaches all flows
// of the person.
public record AgentAccess(
        long tokenId, boolean readOnly, @Nullable FlowSelection selection) {

    public AccessLevel limit(AccessLevel level) {
        AccessLevel highest = readOnly ? AccessLevel.VIEWER : AccessLevel.EDITOR;
        return level.includes(highest) ? highest : level;
    }
}
