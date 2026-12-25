package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record Evaluation(
        EvaluationResult result,

        @Schema(description = "The expression, split where && joins its conditions")
        List<ExpressionPart> parts) {

    public boolean is(EvaluationResult expected) {
        return result == expected;
    }

    public long partsThatAre(EvaluationResult expected) {
        return parts.stream().filter(part -> part.result() == expected).count();
    }
}
