package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ExpressionPart(
        @Schema(description = "Position of the first character in the expression")
        int start,

        @Schema(description = "Position after the last character")
        int end,

        EvaluationResult result,
        List<ExpressionRead> reads) {}
