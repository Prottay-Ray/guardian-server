package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.responsedto.ValidationReportResponse;

public final class ValidationReportMapper {

    private ValidationReportMapper() {}

    public static ValidationReportResponse toResponse(ValidationReport report) {
        return new ValidationReportResponse(report.errors(), report.warnings(), report.isValid());
    }
}
