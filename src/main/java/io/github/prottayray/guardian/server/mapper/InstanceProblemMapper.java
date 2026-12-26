package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.ServerStorageUse;
import io.github.prottayray.guardian.server.model.StageNode;
import io.github.prottayray.guardian.server.responsedto.InstanceProblemResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

// Puts together what instances of one service say about a version.
public final class InstanceProblemMapper {

    public static final String SERVER_STORAGE_MISSING = "SERVER_STORAGE_MISSING";
    public static final String STAGE_UNHANDLED = "STAGE_UNHANDLED";

    private InstanceProblemMapper() {}

    public static List<InstanceProblemResponse> toProblems(
            FlowGraph graph, UUID versionId, long serviceId, List<InstanceState> states) {
        List<InstanceState.VersionState> versions =
                states.stream().flatMap(state -> state.of(versionId).stream()).toList();
        List<InstanceProblemResponse> problems = new ArrayList<>();
        versions.stream()
                .map(InstanceState.VersionState::problem)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .forEach(code -> problems.add(new InstanceProblemResponse(
                        code, null, null, count(versions.stream().filter(version -> code.equals(version.problem()))))));
        int withoutStorage = countWithoutServerStorage(states);
        Set<UUID> needStorage = ServerStorageUse.stagesThatNeedIt(graph);
        for (StageNode stage : graph.stages()) {
            if (Objects.equals(stage.serviceId(), serviceId)) {
                UUID key = stage.stageKey();
                add(problems, SERVER_STORAGE_MISSING, stage, needStorage.contains(key) ? withoutStorage : 0);
                add(
                        problems,
                        STAGE_UNHANDLED,
                        stage,
                        count(versions.stream()
                                .filter(version -> version.unhandledStageKeys().contains(key))));
            }
        }
        return List.copyOf(problems);
    }

    public static int countWithoutServerStorage(List<InstanceState> states) {
        return count(states.stream().filter(state -> state.serverSideStorage() == null));
    }

    private static void add(List<InstanceProblemResponse> problems, String code, StageNode stage, int instances) {
        if (instances > 0) {
            problems.add(new InstanceProblemResponse(code, stage.stageKey(), stage.name(), instances));
        }
    }

    private static int count(Stream<?> found) {
        return (int) found.count();
    }
}
