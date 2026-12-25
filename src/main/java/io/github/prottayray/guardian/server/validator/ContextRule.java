package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;

// Without context propagation the context is always empty, so nothing can be read from it or found through it.
final class ContextRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        if (!context.graph().contextPropagationEnabled()) {
            context.stages().forEach(stage -> checkStage(stage, context.expressions(), issues));
        }
    }

    private static void checkStage(StageNode stage, ExpressionAnalysis expressions, IssueCollector issues) {
        if (stage.identifier() != null && stage.identifier().resolutionPolicy().usesLookup()) {
            issues.error(
                    IssueCode.CONTEXT_NOT_PROPAGATED,
                    stage,
                    StageFields.RESOLUTION_POLICY,
                    stage.identifier().resolutionPolicy()
                            + " finds runs through the context, which this version does not propagate. "
                            + "Use COOKIE_ONLY, or set contextPropagationEnabled to true");
        }
        expressions.resultsOf(stage).forEach((kind, result) -> {
            if (kind == ExpressionKind.INDEX_PARAMS || result.references().contains(CelVariables.CONTEXT)) {
                issues.error(
                        IssueCode.CONTEXT_NOT_PROPAGATED,
                        stage,
                        kind.getField(),
                        "The context is always empty, because this version does not propagate it. Remove what uses "
                                + "it, or set contextPropagationEnabled to true");
            }
        });
    }
}
