package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.mapper.PublicationMapper;
import io.github.prottayray.guardian.server.mapper.SettingStartMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SettingReadiness;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.responsedto.SettingRolloutResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Says for each setting of a flow whether its version has started, and otherwise which instances are missing.
@Slf4j
@Service
@RequiredArgsConstructor
public class SettingRolloutService {

    private static final SettingReadiness UNKNOWN = new SettingReadiness(false, List.of());

    private final VersionReadinessService readiness;
    private final FlowPublicationRepository publications;
    private final FlowVersionRepository versions;
    private final Clock clock;

    // Needs all settings of the flow in one environment.
    public List<SettingRolloutResponse> summarize(List<FlowSetting> current, Caller caller) {
        Map<Long, SettingReadiness> found = readiness.find(current, current).orElse(Map.of());
        Map<Long, PublicationState> restored = current.stream()
                .filter(FlowSetting::isWaiting)
                .filter(setting -> findRestored(setting) != null)
                .collect(Collectors.toMap(FlowSetting::getId, this::findRestored));
        Set<Long> versionIds = new HashSet<>();
        current.stream().flatMap(SettingStartMapper::versionIds).forEach(versionIds::add);
        restored.values().stream().map(PublicationState::flowVersionId).forEach(versionIds::add);
        Map<Long, Integer> numbers = versions.findNumbers(versionIds);
        Instant now = clock.instant();
        log.debug("{} of {} settings go back to an earlier one when cancelled", restored.size(), current.size());
        return current.stream()
                .map(setting -> {
                    SettingReadiness known = found.getOrDefault(setting.getId(), UNKNOWN);
                    return new SettingRolloutResponse(
                            setting.getId(),
                            SettingStartMapper.toResponse(setting, numbers, now),
                            known.instancesKnown(),
                            known.services().stream()
                                    .map(service -> SettingStartMapper.toResponse(service, caller.admin()))
                                    .toList(),
                            PublicationMapper.toResponse(restored.get(setting.getId()), numbers));
                })
                .toList();
    }

    private @Nullable PublicationState findRestored(FlowSetting setting) {
        return publications
                .findById(Objects.requireNonNull(setting.getStart().waitingPublicationId()))
                .map(began -> began.findStateToRestore(setting.getState()))
                .orElse(null);
    }
}
