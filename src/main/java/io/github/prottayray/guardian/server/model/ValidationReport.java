package io.github.prottayray.guardian.server.model;

import java.util.List;

public record ValidationReport(List<ValidationIssue> errors, List<ValidationIssue> warnings) {

    public boolean isValid() {
        return errors.isEmpty();
    }
}
