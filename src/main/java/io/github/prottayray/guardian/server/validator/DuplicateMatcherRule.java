package io.github.prottayray.guardian.server.validator;

import io.github.prottayray.guardian.server.constant.StageFields;
import io.github.prottayray.guardian.server.enums.IssueCode;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class DuplicateMatcherRule implements FlowRule {

    private record MatcherKey(Long serviceId, String matcher) {

        static MatcherKey of(StageNode stage) {
            return new MatcherKey(
                    stage.serviceId(), stage.identifier().requestMatcher().strip());
        }
    }

    @Override
    public void check(FlowValidationContext context, IssueCollector issues) {
        Map<MatcherKey, List<StageNode>> stagesByMatcher = context.stages().stream()
                .filter(stage -> stage.identifier() != null)
                .collect(Collectors.groupingBy(MatcherKey::of, LinkedHashMap::new, Collectors.toList()));
        stagesByMatcher.values().stream()
                .filter(stages -> stages.size() > 1)
                .flatMap(List::stream)
                .forEach(stage -> issues.warn(
                        IssueCode.AMBIGUOUS_MATCHER,
                        stage,
                        StageFields.REQUEST_MATCHER,
                        "Another stage of this service has the same matcher; only the run's state tells them apart"));
    }
}
