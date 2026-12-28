package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.enums.StartState;
import io.github.prottayray.guardian.server.model.MissingInstance;
import io.github.prottayray.guardian.server.model.NewRuns;
import io.github.prottayray.guardian.server.model.ServiceReadiness;
import io.github.prottayray.guardian.server.responsedto.MissingInstancesResponse;
import io.github.prottayray.guardian.server.responsedto.NewRunsResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceReadinessResponse;
import io.github.prottayray.guardian.server.responsedto.SettingStartResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// Says whether a setting waits, for what, and what runs until then.
public final class SettingStartMapper {

    private SettingStartMapper() {}

    public static SettingStartResponse toResponse(FlowSetting setting, Map<Long, Integer> versionNumbers, Instant now) {
        return new SettingStartResponse(
                setting.isWaiting() ? StartState.WAITING : StartState.STARTED,
                setting.getStart().waitingSince(),
                setting.getStart().startedAt(),
                setting.getStart().isLate(now),
                toNewRuns(setting, versionNumbers));
    }

    // The versions whose numbers a response needs.
    public static Stream<Long> versionIds(FlowSetting setting) {
        return Stream.concat(
                Stream.of(setting.getFlowVersionId()),
                setting.getAudiences().stream()
                        .map(SettingAudience::previousVersionId)
                        .filter(id -> id != null));
    }

    // Instances are only shown to administrators, because they have addresses.
    public static ServiceReadinessResponse toResponse(ServiceReadiness service, boolean withIds) {
        Map<String, List<String>> byReason = service.missing().stream()
                .collect(Collectors.groupingBy(
                        MissingInstance::reason,
                        TreeMap::new,
                        Collectors.mapping(MissingInstance::instanceId, Collectors.toList())));
        return new ServiceReadinessResponse(
                service.serviceId(),
                service.serviceName(),
                service.connectedInstances(),
                service.connectedInstances() - service.missing().size(),
                byReason.entrySet().stream()
                        .map(entry -> new MissingInstancesResponse(
                                entry.getKey(), entry.getValue().size(), withIds ? entry.getValue() : List.of()))
                        .toList(),
                service.lostInstanceIds().size(),
                withIds ? service.lostInstanceIds() : List.of());
    }

    private static List<NewRunsResponse> toNewRuns(FlowSetting setting, Map<Long, Integer> versionNumbers) {
        Map<NewRuns, List<String>> byRuns = setting.getAudiences().stream()
                .map(SettingAudience::audienceId)
                .sorted()
                .collect(Collectors.groupingBy(audienceId -> withoutFallback(setting, audienceId)));
        return byRuns.entrySet().stream()
                .map(entry -> new NewRunsResponse(
                        entry.getValue().stream()
                                .filter(audienceId -> !SettingAudience.WHOLE_ENVIRONMENT.equals(audienceId))
                                .toList(),
                        entry.getKey().versionId(),
                        entry.getKey().versionId() == null
                                ? null
                                : versionNumbers.get(entry.getKey().versionId()),
                        entry.getKey().mode()))
                .sorted((first, second) -> first.audienceIds()
                        .toString()
                        .compareTo(second.audienceIds().toString()))
                .toList();
    }

    private static NewRuns withoutFallback(FlowSetting setting, String audienceId) {
        NewRuns runs = setting.findNewRuns(audienceId).orElse(NewRuns.NONE);
        return new NewRuns(runs.versionId(), runs.mode(), null);
    }
}
