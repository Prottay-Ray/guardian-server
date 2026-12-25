package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.CelVariables;
import io.github.prottayray.guardian.server.enums.ExpressionKind;
import io.github.prottayray.guardian.server.enums.LookupProblem;
import io.github.prottayray.guardian.server.enums.LookupResult;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.LookupValues;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.model.TriedLookup;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

// Finds the run of a request by its values, and says by which. Finds none when several runs have them.
record RunLookup(Map<StageNode, LookupValues> searches, Map<RunState, LookupValues> runs, List<RunState> matching) {

    static LookupValues valuesOf(RunState run, @Nullable StageNode stage, ExpressionEvaluator evaluator, long now) {
        if (run.hasEnded()) {
            return LookupValues.none(LookupProblem.ENDED);
        }
        if (run.isExpired(now)) {
            return LookupValues.none(LookupProblem.EXPIRED);
        }
        if (run.storage() == StoragePolicy.CLIENT) {
            return LookupValues.none(LookupProblem.IN_COOKIE);
        }
        if (stage == null || ExpressionEvaluator.sourceOf(stage, ExpressionKind.INDEX_PARAMS) == null) {
            return LookupValues.none(LookupProblem.NO_INDEX_PARAMS);
        }
        return evaluator
                .evaluateGroups(stage, ExpressionKind.INDEX_PARAMS, Map.of(CelVariables.CONTEXT, run.context()))
                .orElseGet(() -> LookupValues.none(LookupProblem.INVALID_EXPRESSION));
    }

    static RunLookup search(Map<StageNode, LookupValues> searches, Map<RunState, LookupValues> runs) {
        List<RunState> matching = runs.entrySet().stream()
                .filter(run -> searches.values().stream().anyMatch(search -> isAnswer(search, run.getValue())))
                .map(Map.Entry::getKey)
                .toList();
        return new RunLookup(searches, runs, matching);
    }

    @Nullable RunState found() {
        return matching.size() == 1 ? matching.get(0) : null;
    }

    // Those that looked for a value of the run.
    List<StageNode> stagesFor(RunState run) {
        return searches.entrySet().stream()
                .filter(search -> isAnswer(search.getValue(), runs.get(run)))
                .map(Map.Entry::getKey)
                .toList();
    }

    TriedLookup describe(KnownRuns knownRuns) {
        return new TriedLookup(
                result(),
                searches.entrySet().stream()
                        .map(search -> new TriedLookup.Search(
                                search.getKey().stageKey(), ValueReader.shorten(search.getValue())))
                        .toList(),
                runs.entrySet().stream()
                        .map(run -> new TriedLookup.SearchedRun(
                                run.getKey().stageKey(),
                                knownRuns.isOfBrowser(run.getKey()),
                                matching.contains(run.getKey()),
                                ValueReader.shorten(run.getValue())))
                        .toList());
    }

    private LookupResult result() {
        if (searches.values().stream().allMatch(search -> search.groups().isEmpty())) {
            return LookupResult.NO_VALUES;
        }
        return switch (matching.size()) {
            case 0 -> LookupResult.NO_RUN;
            case 1 -> LookupResult.FOUND;
            default -> LookupResult.SEVERAL_RUNS;
        };
    }

    // One group with all of its values is enough.
    private static boolean isAnswer(LookupValues search, LookupValues run) {
        return !Collections.disjoint(search.groups(), run.groups());
    }

    @Override
    public String toString() {
        return "RunLookup[" + result() + "]";
    }
}
