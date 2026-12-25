package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.EvaluationResult;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.model.Evaluation;
import io.github.prottayray.guardian.server.model.MatcherEvaluation;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

// How the matchers of the stages went for one request.
record StageMatches(List<Match> all, List<StageNode> broken) {

    private static final int MOST_SHOWN = 3;

    // Without a service, those of every service.
    static StageMatches find(
            List<StageNode> stages, @Nullable Long serviceId, ExpressionEvaluator evaluator, Map<String, ?> request) {
        List<StageNode> possible = stages.stream()
                .filter(stage -> serviceId == null || serviceId.equals(stage.serviceId()))
                .filter(stage -> ExpressionEvaluator.sourceOf(stage, ExpressionKind.REQUEST_MATCHER) != null)
                .toList();
        List<StageNode> broken = new ArrayList<>();
        List<Match> all = new ArrayList<>();
        for (StageNode stage : possible) {
            evaluator
                    .evaluate(stage, ExpressionKind.REQUEST_MATCHER, request)
                    .ifPresentOrElse(evaluation -> all.add(new Match(stage, evaluation)), () -> broken.add(stage));
        }
        return new StageMatches(all, broken);
    }

    // A request only goes to one service. Those with a stage that matches count before those with one that fails.
    boolean isForSeveralServices() {
        return services().size() > 1;
    }

    StageMatches ofOneService() {
        Set<Optional<Long>> services = services();
        return new StageMatches(
                all.stream()
                        .filter(match -> services.isEmpty() || services.contains(serviceOf(match)))
                        .toList(),
                broken);
    }

    boolean hasFailure() {
        return all.stream().anyMatch(match -> match.evaluation().is(EvaluationResult.ERROR));
    }

    List<StageNode> stages() {
        return withResult(EvaluationResult.TRUE).map(Match::stage).toList();
    }

    List<MatcherEvaluation> closest(ExpressionEvaluator evaluator, Map<String, ?> request) {
        Comparator<Match> byDistance = Comparator.comparingLong(StageMatches::distanceOf);
        return all.stream()
                .sorted(byDistance)
                .limit(MOST_SHOWN)
                .map(match -> new MatcherEvaluation(
                        match.stage().stageKey(),
                        evaluator.explain(match.stage(), ExpressionKind.REQUEST_MATCHER, request, match.evaluation())))
                .toList();
    }

    private static long distanceOf(Match match) {
        return switch (match.evaluation().result()) {
            case ERROR -> Long.MIN_VALUE;
            case TRUE -> Long.MIN_VALUE + 1;
            default -> -match.evaluation().partsThatAre(EvaluationResult.TRUE);
        };
    }

    private Set<Optional<Long>> services() {
        Set<Optional<Long>> matching =
                withResult(EvaluationResult.TRUE).map(StageMatches::serviceOf).collect(Collectors.toSet());
        return matching.isEmpty()
                ? withResult(EvaluationResult.ERROR)
                        .map(StageMatches::serviceOf)
                        .collect(Collectors.toSet())
                : matching;
    }

    private Stream<Match> withResult(EvaluationResult result) {
        return all.stream().filter(match -> match.evaluation().is(result));
    }

    private static Optional<Long> serviceOf(Match match) {
        return Optional.ofNullable(match.stage().serviceId());
    }

    record Match(StageNode stage, Evaluation evaluation) {}
}
