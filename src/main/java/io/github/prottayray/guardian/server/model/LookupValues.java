package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.LookupProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record LookupValues(
        List<ValueGroup> groups,

        @Schema(description = "Why there are no groups. Null when there are some") @Nullable LookupProblem problem,

        @Schema(description = "What the expression read") List<ExpressionRead> reads) {

    public static LookupValues none(LookupProblem problem) {
        return new LookupValues(List.of(), problem, List.of());
    }
}
