package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowEnvironment;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.github.prottayray.guardian.server.enums.EnvironmentType;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowEnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Decides whether a flow may get a setting. Callers must hold the lock on the flow.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PublicationCheckService {

    private final EnvironmentRepository environments;
    private final FlowEnvironmentRepository settings;
    private final FlowVersionRepository versions;
    private final FlowGraphReader graphReader;
    private final FlowValidationService validationService;

    // The current setting is null when a new one is added.
    public void requireAllowed(
            Flow flow, long environmentId, @Nullable FlowEnvironment current, PublicationState requested) {
        long flowId = flow.getId();
        requireSuitableEnvironment(environmentId, requested);
        requireNoOverlap(settings.findByFlowIdAndEnvironmentId(flowId, environmentId), current, requested);
        FlowVersion version = requireFinalizedVersion(flowId, requested.flowVersionId());
        if (requested.enabled()) {
            requireEffect(version, requested.enforcementMode());
            if (current == null || startsVersion(current.getState(), requested)) {
                validationService.requirePublishable(graphReader.read(version), flow.getProjectId());
            }
        }
        log.debug("Flow {} may use version {} in environment {}", flowId, version.getId(), environmentId);
    }

    // The shared lock stops the environment from being switched off until the change commits.
    private void requireSuitableEnvironment(long environmentId, PublicationState requested) {
        Environment environment = environments
                .findByIdForShare(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment"));
        if (!environment.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "The environment is inactive");
        }
        if (environment.getType() == EnvironmentType.PRODUCTION && !requested.coversWholeEnvironment()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Production cannot be split into audiences");
        }
    }

    private static void requireNoOverlap(
            List<FlowEnvironment> settings, @Nullable FlowEnvironment current, PublicationState requested) {
        List<PublicationState> others = settings.stream()
                .filter(setting -> current == null || !setting.getId().equals(current.getId()))
                .map(FlowEnvironment::getState)
                .toList();
        if (requested.coversWholeEnvironment() && others.stream().anyMatch(PublicationState::coversWholeEnvironment)) {
            throw new ApiException(
                    ErrorCode.SETTING_EXISTS, "The flow already has a setting for the whole environment");
        }
        List<String> taken = others.stream()
                .flatMap(other -> other.audienceIds().stream())
                .filter(requested.audienceIds()::contains)
                .toList();
        if (!taken.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SETTING_EXISTS,
                    "Another setting of the flow already covers some of the audiences",
                    Map.of("audienceIds", taken));
        }
    }

    private FlowVersion requireFinalizedVersion(long flowId, long versionId) {
        FlowVersion version = versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        if (!version.isFinalized()) {
            throw new ApiException(ErrorCode.VERSION_NOT_FINALIZED, "Only a finalized version can be published");
        }
        return version;
    }

    private static void requireEffect(FlowVersion version, EnforcementMode mode) {
        if (mode == EnforcementMode.DISABLED && !version.isContextPropagationEnabled()) {
            throw new ApiException(
                    ErrorCode.NOTHING_ENABLED,
                    "The version does not propagate context, so it has no effect without enforcement");
        }
    }

    // A running version is not validated again, so that its mode can always be lowered in an emergency.
    private static boolean startsVersion(PublicationState current, PublicationState requested) {
        return !current.enabled() || !current.flowVersionId().equals(requested.flowVersionId());
    }
}
