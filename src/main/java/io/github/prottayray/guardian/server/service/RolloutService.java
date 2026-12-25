package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.model.VersionDelivery;
import io.github.prottayray.guardian.server.model.VersionUse;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Decides from when each audience of a setting starts new runs with its version.
// Callers must hold the lock on the flow, and must not have changed the setting yet.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class RolloutService {

    private final FlowSettingRepository settings;
    private final VersionDeliveryRepository deliveries;

    public Set<SettingAudience> plan(long flowId, long environmentId, PublicationState state, Instant now) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
        deliveries.forgetUnused(flowId, environmentId, now);
        List<VersionDelivery> delivered = deliveries.findByVersion(flowId, environmentId, state.flowVersionId());
        List<String> audienceIds =
                state.coversWholeEnvironment() ? List.of(SettingAudience.WHOLE_ENVIRONMENT) : state.audienceIds();
        log.debug("Planning version {} of flow {} for {} audiences", state.flowVersionId(), flowId, audienceIds.size());
        return audienceIds.stream()
                .map(audienceId -> {
                    VersionUse use = plan(current, delivered, audienceId, state, now);
                    return new SettingAudience(
                            flowId, environmentId, audienceId, use.effectiveAt(), use.previousVersionId());
                })
                .collect(Collectors.toSet());
    }

    // Call it before and after every change of a setting. What was used until now stays available to running flows.
    public void recordUse(long flowId, long environmentId, Instant now) {
        log.debug("Recording the versions of flow {} in environment {}", flowId, environmentId);
        deliveries.recordUse(flowId, environmentId, now);
    }

    private static VersionUse plan(
            List<FlowSetting> settings,
            List<VersionDelivery> delivered,
            String audienceId,
            PublicationState state,
            Instant now) {
        Instant deliveredSince = findStart(delivered, audienceId).orElse(now);
        return findUse(settings, audienceId)
                .or(() -> findUse(settings, SettingAudience.WHOLE_ENVIRONMENT))
                .map(use -> use.changeTo(state.flowVersionId(), state.enabled(), deliveredSince, now))
                .orElseGet(() -> VersionUse.ofNewFlow(state.flowVersionId(), state.enabled(), now));
    }

    private static Optional<VersionUse> findUse(List<FlowSetting> settings, String audienceId) {
        return settings.stream()
                .flatMap(setting -> setting.getAudiences().stream()
                        .filter(audience -> audience.audienceId().equals(audienceId))
                        .map(audience -> new VersionUse(
                                setting.getFlowVersionId(),
                                setting.isEnabled(),
                                audience.effectiveAt(),
                                audience.previousVersionId())))
                .findFirst();
    }

    private static Optional<Instant> findStart(List<VersionDelivery> delivered, String audienceId) {
        return delivered.stream()
                .filter(delivery -> SettingAudience.WHOLE_ENVIRONMENT.equals(delivery.audienceId())
                        || delivery.audienceId().equals(audienceId))
                .map(VersionDelivery::deliveredSince)
                .min(Instant::compareTo);
    }
}
