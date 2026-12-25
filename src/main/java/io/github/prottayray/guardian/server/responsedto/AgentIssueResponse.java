package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.IssueCode;
import org.jspecify.annotations.Nullable;

// A finding of the validation, with the stage key that the agent used.
public record AgentIssueResponse(
        IssueCode code,
        String message,
        @Nullable String stageKey,
        @Nullable String field) {}
