package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.IssueCode;
import org.jspecify.annotations.Nullable;

// The stage key is the one that the agent used.
public record AgentIssueResponse(
        IssueCode code,
        String message,
        @Nullable String stageKey,
        @Nullable String field) {}
