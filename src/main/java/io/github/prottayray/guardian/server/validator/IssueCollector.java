package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import java.util.ArrayList;
import java.util.List;

final class IssueCollector {

    private final List<ValidationIssue> errors = new ArrayList<>();
    private final List<ValidationIssue> warnings = new ArrayList<>();

    void error(IssueCode code, StageNode stage, String field, String message) {
        errors.add(new ValidationIssue(code, message, stage.stageKey(), field));
    }

    void flowError(IssueCode code, String field, String message) {
        errors.add(new ValidationIssue(code, message, null, field));
    }

    void warn(IssueCode code, StageNode stage, String field, String message) {
        warnings.add(new ValidationIssue(code, message, stage.stageKey(), field));
    }

    ValidationReport toReport() {
        return new ValidationReport(List.copyOf(errors), List.copyOf(warnings));
    }
}
