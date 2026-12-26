package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// Checks that identifier lookups can find a run stored by the preceding stages.
final class LookupRule implements FlowRule {

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        // Then ContextRule rejects every lookup.
        if (!context.graph().contextPropagationEnabled()) {
            return;
        }
        for (StageNode stage : context.stages()) {
            context.expressions()
                    .resultOf(stage, ExpressionKind.LOOKUP_PARAMS)
                    .ifPresent(lookup -> checkLookup(stage, lookup, context, issues));
        }
    }

    private static void checkLookup(
            StageNode stage, ExpressionResult lookup, FlowValidationContext context, IssueCollector issues) {
        List<StageNode> sources = context.predecessorsOf(stage);
        List<StageNode> unresolvable = sources.stream()
                .filter(source -> !canResolve(lookup, source, context.expressions()))
                .toList();
        boolean hasCookieFallback = stage.identifier().resolutionPolicy() == ResolutionPolicy.COOKIE_OR_IDENTIFIER;
        boolean valid = hasCookieFallback ? unresolvable.size() < sources.size() : unresolvable.isEmpty();
        if (!valid) {
            String names = unresolvable.stream().map(StageNode::name).collect(Collectors.joining("\", \"", "\"", "\""));
            issues.error(
                    IssueCode.UNRESOLVABLE_LOOKUP,
                    stage,
                    StageFields.LOOKUP_PARAMS,
                    "The lookup cannot find a run after " + names + ". That needs server-side storage and index "
                            + "parameters there, with a group that has the same name and number of values as one here");
        }
    }

    private static boolean canResolve(ExpressionResult lookup, StageNode source, ExpressionAnalysis expressions) {
        return source.keepsRunOnServer()
                && expressions
                        .resultOf(source, ExpressionKind.INDEX_PARAMS)
                        .filter(index -> mayShareGroup(lookup, index))
                        .isPresent();
    }

    // Groups that only evaluation can determine are assumed to match; ExpressionRule warns about them.
    private static boolean mayShareGroup(ExpressionResult lookup, ExpressionResult index) {
        if (lookup.groups().isEmpty() || index.groups().isEmpty()) {
            return true;
        }
        Set<Map.Entry<String, Integer>> indexed = index.groups().get().entrySet();
        return lookup.groups().get().entrySet().stream().anyMatch(indexed::contains);
    }
}
