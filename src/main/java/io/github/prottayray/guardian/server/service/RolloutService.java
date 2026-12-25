package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.entity.SettingAudience;
import io.github.prottayray.guardian.server.model.VersionUse;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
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
    private final FlowPublicationRepository publications;

    public Set<SettingAudience> plan(long flowId, long environmentId, PublicationState state, Instant now) {
        List<FlowSetting> current = settings.findByFlowIdAndEnvironmentId(flowId, environmentId);
        List<FlowPublication> earlier = publications.findByVersion(flowId, environmentId, state.flowVersionId());
        List<String> audienceIds =
                state.coversWholeEnvironment() ? List.of(SettingAudience.WHOLE_ENVIRONMENT) : state.audienceIds();
        log.debug("Planning version {} of flow {} for {} audiences", state.flowVersionId(), flowId, audienceIds.size());
        return audienceIds.stream()
                .map(audienceId -> {
                    VersionUse use = plan(current, earlier, audienceId, state, now);
                    return new SettingAudience(
                            flowId, environmentId, audienceId, use.effectiveAt(), use.previousVersionId());
                })
                .collect(Collectors.toSet());
    }

    private static VersionUse plan(
            List<FlowSetting> settings,
            List<FlowPublication> earlier,
            String audienceId,
            PublicationState state,
            Instant now) {
        Instant firstPublished = findFirstPublication(earlier, audienceId).orElse(now);
        return findUse(settings, audienceId)
                .or(() -> findUse(settings, SettingAudience.WHOLE_ENVIRONMENT))
                .map(use -> use.changeTo(state.flowVersionId(), state.enabled(), firstPublished, now))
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

    // The same rule decides which versions are delivered to an audience.
    private static Optional<Instant> findFirstPublication(List<FlowPublication> publications, String audienceId) {
        return publications.stream()
                .filter(publication -> publication.getNewState().coversWholeEnvironment()
                        || publication.getNewState().audienceIds().contains(audienceId))
                .map(FlowPublication::getPublishedAt)
                .min(Instant::compareTo);
    }
}
