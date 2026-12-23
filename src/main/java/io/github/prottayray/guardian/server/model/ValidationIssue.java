package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.IssueCode;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ValidationIssue(
        IssueCode code,
        String message,
        @Nullable UUID stageKey,
        @Nullable String field) {}
