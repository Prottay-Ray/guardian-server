package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ProblemDetail;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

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

    static ProblemDetail invalidFields(List<Map<String, String>> errors) {
        ProblemDetail problem = of(ErrorCode.INVALID_REQUEST, "The request is invalid");
        problem.setProperty("errors", errors);
        return problem;
    }

    // Empty when the JSON could not be read for another reason.
    public static List<Map<String, String>> unknownFields(@Nullable Throwable failure) {
        return failure instanceof UnrecognizedPropertyException unknown
                ? List.of(Map.of("field", pathOf(unknown), "message", "is not a known field"))
                : List.of();
    }

    // Such as stages[2].name.
    public static String pathOf(JacksonException failure) {
        String path = failure.getPath().stream()
                .map(step ->
                        step.getPropertyName() == null ? "[" + step.getIndex() + "]" : "." + step.getPropertyName())
                .collect(Collectors.joining());
        return path.startsWith(".") ? path.substring(1) : path;
    }
}
