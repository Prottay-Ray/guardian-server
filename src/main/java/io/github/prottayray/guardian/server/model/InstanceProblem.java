package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/*
 * Something that does not work with a version in instances of one service. Without a stage, they cannot use the version
 * at all, or let every request through because the service only monitors the flow. The list of flows and the page of a
 * flow both start from here, so that they never disagree.
 */
public record InstanceProblem(
        String code,
        @Nullable UUID stageKey,
        @Nullable String stageName,
        int instances,
        @Nullable Boolean usesOlderVersion) {

    public static final String SERVER_STORAGE_MISSING = "SERVER_STORAGE_MISSING";
    public static final String STAGE_UNHANDLED = "STAGE_UNHANDLED";
    public static final String MONITORED_BY_SERVICE = "MONITORED_BY_SERVICE";

    // The instance is connected and does not have the version yet, or did not say yet whether it can use it.
    public static final String NOT_CONFIRMED = "NOT_CONFIRMED";
    public static final String NOT_REPORTED = "NOT_REPORTED";

    public static List<InstanceProblem> find(
            FlowGraph graph, UUID versionId, long serviceId, EnforcementMode mode, List<InstanceState> states) {
        List<InstanceState.VersionState> versions =
                states.stream().flatMap(state -> state.of(versionId).stream()).toList();
        List<InstanceProblem> problems = new ArrayList<>(findOfVersion(mode, versions));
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

    public boolean stopsVersion() {
        return stageKey == null && !isMonitoring();
    }

    public boolean isMonitoring() {
        return MONITORED_BY_SERVICE.equals(code);
    }

    // One without an older version is worse than one that did not say. Null also when there are no answers.
    public static @Nullable Boolean worstOf(Stream<@Nullable Boolean> usesOlderVersion) {
        List<@Nullable Boolean> answers = usesOlderVersion.toList();
        if (answers.contains(Boolean.FALSE)) {
            return Boolean.FALSE;
        }
        return answers.isEmpty() || answers.contains(null) ? null : Boolean.TRUE;
    }

    public static int countWithoutServerStorage(List<InstanceState> states) {
        return count(states.stream().filter(state -> state.serverSideStorage() == null));
    }

    // Why an instance cannot use a version at all, and null when it can. Its state is null when it said nothing yet.
    public static @Nullable String findObstacle(UUID versionId, boolean needsStorage, @Nullable InstanceState state) {
        if (state == null) {
            return NOT_REPORTED;
        }
        InstanceState.VersionState version = state.of(versionId).orElse(null);
        if (version != null && version.problem() != null) {
            return version.problem();
        }
        if (needsStorage && state.serverSideStorage() == null) {
            return SERVER_STORAGE_MISSING;
        }
        return version == null ? NOT_REPORTED : null;
    }

    private static List<InstanceProblem> findOfVersion(
            EnforcementMode mode, List<InstanceState.VersionState> versions) {
        Map<String, List<InstanceState.VersionState>> byCode = versions.stream()
                .filter(version -> version.problem() != null)
                .collect(Collectors.groupingBy(InstanceState.VersionState::problem, TreeMap::new, Collectors.toList()));
        List<InstanceProblem> problems = new ArrayList<>();
        byCode.forEach((code, found) -> problems.add(ofVersion(code, found)));
        int monitoring = count(versions.stream().filter(InstanceState.VersionState::monitoredByService));
        if (mode == EnforcementMode.ENFORCE && monitoring > 0) {
            problems.add(new InstanceProblem(MONITORED_BY_SERVICE, null, null, monitoring, null));
        }
        return problems;
    }

    private static InstanceProblem ofVersion(String code, List<InstanceState.VersionState> versions) {
        Stream<@Nullable Boolean> answers = versions.stream().map(InstanceState.VersionState::usesOlderVersion);
        return new InstanceProblem(code, null, null, versions.size(), worstOf(answers));
    }

    private static void add(List<InstanceProblem> problems, String code, StageNode stage, int instances) {
        if (instances > 0) {
            problems.add(new InstanceProblem(code, stage.stageKey(), stage.name(), instances, null));
        }
    }

    private static int count(Stream<?> found) {
        return (int) found.count();
    }
}
