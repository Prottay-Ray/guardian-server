package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.model.AudienceScope;
import io.github.prottayray.guardian.server.model.PlannedPublication;
import io.github.prottayray.guardian.server.model.RequestKey;
import io.github.prottayray.guardian.server.model.RequestUse;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Finds other flows that already check a request of a flow that somebody wants to publish. Only equal matchers count,
 * because nobody can say in general whether two expressions fit the same request. It needs two queries, however many
 * flows there are.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestUseService {

    private final StageRepository stages;
    private final FlowSettingRepository settings;

    // The IDs of the flows for each request, with the strictest mode that they have for these audiences.
    public Map<RequestKey, Map<Long, EnforcementMode>> findInOtherFlows(PlannedPublication planned) {
        List<RequestUse> uses = findUses(planned);
        Map<Long, FlowSetting> overlapping = findOverlapping(planned, uses);
        Map<RequestKey, Map<Long, EnforcementMode>> found = uses.stream()
                .filter(use -> overlapping.containsKey(use.settingId()))
                .collect(Collectors.groupingBy(
                        RequestKey::of,
                        Collectors.mapping(
                                use -> overlapping.get(use.settingId()),
                                Collectors.toMap(
                                        FlowSetting::getFlowId,
                                        FlowSetting::getEnforcementMode,
                                        RequestUseService::stricter))));
        log.debug("Other flows check {} requests of flow {}", found.size(), planned.flowId());
        return found;
    }

    // The query finds every combination of these services and matchers, also one that no stage has.
    private List<RequestUse> findUses(PlannedPublication planned) {
        Set<RequestKey> requests =
                planned.stagesWithRequest().stream().map(RequestKey::of).collect(Collectors.toSet());
        if (requests.isEmpty()) {
            return List.of();
        }
        return stages
                .findUsesInOtherFlows(
                        planned.flowId(),
                        planned.environmentId(),
                        requests.stream().map(RequestKey::serviceId).collect(Collectors.toSet()),
                        requests.stream().map(RequestKey::matcher).collect(Collectors.toSet()),
                        EnforcementMode.CONTEXT_ONLY)
                .stream()
                .filter(use -> requests.contains(RequestKey.of(use)))
                .filter(use -> !shareRequests(planned, use))
                .toList();
    }

    private static boolean shareRequests(PlannedPublication planned, RequestUse use) {
        return planned.graph().sharesRequests() && use.sharesRequests() && planned.projectId() == use.projectId();
    }

    // By their ID: the settings with these uses that are for at least one of the planned audiences.
    private Map<Long, FlowSetting> findOverlapping(PlannedPublication planned, List<RequestUse> uses) {
        if (uses.isEmpty()) {
            return Map.of();
        }
        Set<Long> settingIds = uses.stream().map(RequestUse::settingId).collect(Collectors.toSet());
        Map<Long, List<FlowSetting>> byFlow = settings.findOfSameFlows(settingIds).stream()
                .filter(setting -> setting.getEnvironmentId() == planned.environmentId())
                .collect(Collectors.groupingBy(FlowSetting::getFlowId));
        AudienceScope audiences = planned.audiences();
        return byFlow.values().stream()
                .flatMap(ofFlow -> {
                    List<List<String>> ofAll = ofFlow.stream()
                            .map(setting -> setting.getState().audienceIds())
                            .toList();
                    return ofFlow.stream()
                            .filter(setting -> AudienceScope.of(
                                            setting.getState().audienceIds(), ofAll)
                                    .overlaps(audiences));
                })
                .collect(Collectors.toMap(FlowSetting::getId, Function.identity()));
    }

    private static EnforcementMode stricter(EnforcementMode first, EnforcementMode second) {
        return first.compareTo(second) > 0 ? first : second;
    }
}
