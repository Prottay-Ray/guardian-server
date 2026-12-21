package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import org.springframework.http.ProblemDetail;

public final class ProblemDetails {

    private static final String CODE = "code";

    private ProblemDetails() {}

    public static ProblemDetail of(ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.getStatus(), detail);
        problem.setProperty(CODE, code.name());
        return problem;
    }

    static void addMissingCode(ProblemDetail problem, ErrorCode code) {
        if (problem.getProperties() == null || !problem.getProperties().containsKey(CODE)) {
            problem.setProperty(CODE, code.name());
        }
    }
}
