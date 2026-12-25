package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.Collections;
import java.util.Set;

/*
 * An expression that reads a missing value fails, and a matcher that fails blocks the request. "false && <error>" is
 * false in CEL, so testing the method or path keeps such a failure to the requests that the stage is about.
 */
final class BroadMatcherRule implements FlowRule {

    private static final Set<String> NARROWING = Set.of(CelVariables.REQUEST_METHOD, CelVariables.REQUEST_PATH);

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        for (StageNode stage : context.stages()) {
            context.expressions()
                    .resultOf(stage, ExpressionKind.REQUEST_MATCHER)
                    .filter(ExpressionResult::isValid)
                    .filter(matcher -> Collections.disjoint(matcher.references(), NARROWING))
                    .ifPresent(matcher -> issues.warn(
                            IssueCode.BROAD_MATCHER,
                            stage,
                            StageFields.REQUEST_MATCHER,
                            "The matcher tests neither the method nor the path, so it can block unrelated requests. Add "
                                    + "request.method and request.path to it"));
        }
    }
}
