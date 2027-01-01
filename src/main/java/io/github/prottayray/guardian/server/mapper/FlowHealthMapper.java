package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceProblem;
import io.github.prottayray.guardian.server.model.RunningVersion;
import io.github.prottayray.guardian.server.model.ServiceReport;
import io.github.prottayray.guardian.server.model.WatchedStage;
import io.github.prottayray.guardian.server.responsedto.CountedNamesResponse;
import io.github.prottayray.guardian.server.responsedto.FlowHealthResponse;
import io.github.prottayray.guardian.server.responsedto.HealthProblemResponse;
import io.github.prottayray.guardian.server.responsedto.StageActivityResponse;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

// Two settings can have the same stage or service, which counts once.
public final class FlowHealthMapper {

    private static final int NAMES = 3;

    private FlowHealthMapper() {}

    public static FlowHealthResponse toResponse(
            FlowEnvironment place,
            List<ServiceReport> reports,
            Map<Long, RunningVersion> bySetting,
            Map<WatchedStage, Instant> lastRequests) {
        List<StageActivityResponse> activity = bySetting.entrySet().stream()
                .flatMap(entry ->
                        StageActivityMapper.toResponses(
                                entry.getKey(), place, entry.getValue().graph(), lastRequests)
                                .stream())
                .toList();
        return new FlowHealthResponse(
                place.environmentId(),
                toProblems(reports),
                countFailingStages(reports),
                countServices(reports, report -> report.problems().stream().anyMatch(InstanceProblem::stopsVersion)),
                countServices(reports, report -> report.problems().stream().anyMatch(InstanceProblem::isMonitoring)),
                InstanceProblem.worstOf(reports.stream()
                        .flatMap(ServiceReport::problemsThatCanBlock)
                        .map(InstanceProblem::usesOlderVersion)),
                countServices(reports, report -> report.connectedInstances() == 0),
                reports.stream().mapToInt(ServiceReport::silentInstances).sum(),
                count(activity, StageActivityResponse::stageKey, StageActivityResponse::stageName)
                        .count(),
                count(
                        activity.stream()
                                .filter(stage -> stage.lastRequestAt() == null)
                                .toList(),
                        StageActivityResponse::stageKey,
                        StageActivityResponse::stageName));
    }

    private static List<HealthProblemResponse> toProblems(List<ServiceReport> reports) {
        Map<String, List<InstanceProblem>> byCode = reports.stream()
                .flatMap(report -> report.problems().stream())
                .collect(Collectors.groupingBy(InstanceProblem::code, TreeMap::new, Collectors.toList()));
        return byCode.entrySet().stream()
                .map(entry -> new HealthProblemResponse(
                        entry.getKey(),
                        (int) entry.getValue().stream()
                                .map(InstanceProblem::stageKey)
                                .filter(Objects::nonNull)
                                .distinct()
                                .count(),
                        reports.stream()
                                .mapToInt(report -> mostInstances(report, entry.getKey()))
                                .sum()))
                .toList();
    }

    private static int mostInstances(ServiceReport report, String code) {
        return report.problems().stream()
                .filter(problem -> problem.code().equals(code))
                .mapToInt(InstanceProblem::instances)
                .max()
                .orElse(0);
    }

    private static CountedNamesResponse countFailingStages(List<ServiceReport> reports) {
        return count(
                reports.stream()
                        .flatMap(report -> report.problems().stream())
                        .filter(problem -> problem.stageKey() != null)
                        .toList(),
                InstanceProblem::stageKey,
                InstanceProblem::stageName);
    }

    private static CountedNamesResponse countServices(List<ServiceReport> reports, Predicate<ServiceReport> isMeant) {
        return count(reports.stream().filter(isMeant).toList(), ServiceReport::serviceId, ServiceReport::serviceName);
    }

    private static <T> CountedNamesResponse count(
            Collection<T> found, Function<T, ? extends @Nullable Object> id, Function<T, @Nullable String> name) {
        Map<@Nullable Object, T> distinct = new LinkedHashMap<>();
        found.forEach(item -> distinct.putIfAbsent(id.apply(item), item));
        return new CountedNamesResponse(
                distinct.size(),
                distinct.values().stream()
                        .map(name)
                        .filter(Objects::nonNull)
                        .limit(NAMES)
                        .toList());
    }
}
