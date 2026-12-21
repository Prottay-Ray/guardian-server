package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.ValidationIssue;
import java.util.List;

public record ValidationReportResponse(List<ValidationIssue> errors, List<ValidationIssue> warnings, boolean valid) {}
