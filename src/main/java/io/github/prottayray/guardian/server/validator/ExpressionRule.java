package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;

final class ExpressionRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            context.expressions().resultsOf(stage).forEach((kind, result) -> report(stage, kind, result, issues));
        }
    }

    private static void report(StageNode stage, ExpressionKind kind, ExpressionResult result, IssueCollector issues) {
        result.errors().forEach(message -> issues.error(IssueCode.INVALID_EXPRESSION, stage, kind.getField(), message));
        result.warnings()
                .forEach(message -> issues.warn(IssueCode.INVALID_EXPRESSION, stage, kind.getField(), message));
        if (!kind.isPredicate() && result.isValid() && result.groups().isEmpty()) {
            issues.warn(
                    IssueCode.UNVERIFIED_GROUPS,
                    stage,
                    kind.getField(),
                    "The names of these groups are only known when a request arrives, so nobody can check now whether "
                            + "they match those of other stages. Write them as {\"name\": [value]} if you can");
        }
    }
}
