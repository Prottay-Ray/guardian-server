package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.FlowTopology;
import io.github.prottayray.guardian.server.model.StageNode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// How a run goes on after a stage, and what is left of it.
final class RunProgress {

    private final Map<UUID, StageNode> stages;
    private final FlowTopology topology;

    RunProgress(FlowGraph graph) {
        stages = graph.stages().stream()
                .collect(Collectors.toMap(
                        StageNode::stageKey, Function.identity(), (first, second) -> first, LinkedHashMap::new));
        topology = new FlowTopology(graph);
    }

    Optional<StageNode> stage(UUID stageKey) {
        return Optional.ofNullable(stages.get(stageKey));
    }

    boolean endsRun(StageNode stage) {
        return topology.successorsOf(stage.stageKey()).isEmpty();
    }

    // A draft can lack these settings.
    static boolean canKeepRun(StageNode stage) {
        return stage.storagePolicy() != null && stage.ttlMs() != null;
    }

    static List<String> removedFrom(Map<String, Object> context, StageNode stage) {
        List<String> whitelist = stage.contextWhitelist();
        return whitelist == null
                ? List.of()
                : context.keySet().stream()
                        .filter(key -> !whitelist.contains(key))
                        .toList();
    }

    RunState moveOn(@Nullable RunState before, StageNode stage, Map<String, Object> context, long now) {
        Map<String, Object> kept = new LinkedHashMap<>(context);
        removedFrom(context, stage).forEach(kept::remove);
        long startedAt = before == null ? now : before.startedAt();
        boolean isRepeated = before != null && before.stageKey().equals(stage.stageKey());
        return new RunState(
                before == null ? RunState.NEW : before.id(),
                stage.stageKey(),
                isRepeated ? before.stageCount() + 1 : 1,
                stage.storagePolicy(),
                startedAt,
                now,
                Math.min(now + stage.ttlMs(), startedAt + Limits.RUN_MS),
                stage.keepsRunOnServer() ? null : cookieStayEndsAt(before, stage, now),
                kept,
                false);
    }

    // Fixed when the run enters the cookie, so that an old cookie is worthless after a certain time.
    private long cookieStayEndsAt(@Nullable RunState before, StageNode stage, long now) {
        return before == null || before.cookieStayEndsAt() == null
                ? now + longestStayFrom(stage, new HashMap<>())
                : before.cookieStayEndsAt();
    }

    private long longestStayFrom(StageNode stage, Map<UUID, Long> known) {
        if (stage.storagePolicy() != StoragePolicy.CLIENT || stage.ttlMs() == null) {
            return 0;
        }
        // While a stage is being calculated it has the longest time, which is right for a loop.
        Long calculated = known.putIfAbsent(stage.stageKey(), Limits.CLIENT_STORAGE_TTL_MS);
        if (calculated != null) {
            return calculated;
        }
        long longest = topology.successorsOf(stage.stageKey()).stream()
                .map(stages::get)
                // A draft can still have a storage policy at a last stage, but nothing is kept there.
                .mapToLong(next -> next == null || endsRun(next) ? 0 : longestStayFrom(next, known))
                .max()
                .orElse(0);
        long stay = Math.min(longest + stage.ttlMs(), Limits.CLIENT_STORAGE_TTL_MS);
        known.put(stage.stageKey(), stay);
        return stay;
    }
}
