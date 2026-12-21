package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.IssueCode;
import java.util.UUID;

public record ValidationIssue(IssueCode code, String message, UUID stageKey, String field) {}
