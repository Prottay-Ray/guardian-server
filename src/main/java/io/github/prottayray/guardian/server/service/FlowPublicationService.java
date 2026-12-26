package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.mapper.PublicationMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.PublicationNote;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.RemoveSettingRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class FlowPublicationService {

    private final FlowLockService flowLocks;
    private final EnvironmentRepository environments;
    private final FlowSettingRepository settings;
    private final FlowPublicationRepository publications;
    private final PublicationCheckService checks;
    private final FlowResponseAssembler responses;
    private final RolloutService rollouts;
    private final DatabaseClockRepository databaseClock;
    private final AuditService audit;

    public FlowResponse publish(long flowId, long environmentId, PublishRequest request, Caller caller) {
        Flow flow = lock(flowId, environmentId, caller);
        PublicationState state = PublicationMapper.toState(request);
        checks.requireAllowed(flow, environmentId, null, state);
        PublicationNote note = note(caller, request.comment());
        FlowSetting setting = settings.saveAndFlush(new FlowSetting(
                flowId, environmentId, state, rollouts.plan(flowId, environmentId, state, note.at()), note));
        record(setting, null, state, note);
        return responses.toResponse(flow, caller);
    }

    public FlowResponse update(SettingReference reference, UpdateSettingRequest request, Caller caller) {
        Flow flow = lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = requireCurrent(reference, request.revision());
        PublicationState before = setting.getState();
        PublicationState after = PublicationMapper.toState(request);
        if (after.equals(before)) {
            log.info("Setting {} of flow {} already has the requested state", setting.getId(), flow.getId());
            return responses.toResponse(flow, caller);
        }
        checks.requireAllowed(flow, reference.environmentId(), setting, after);
        PublicationNote note = note(caller, request.comment());
        setting.change(after, rollouts.plan(flow.getId(), reference.environmentId(), after, note.at()), note);
        settings.saveAndFlush(setting);
        record(setting, before, after, note);
        return responses.toResponse(flow, caller);
    }

    public FlowResponse remove(SettingReference reference, RemoveSettingRequest request, Caller caller) {
        Flow flow = lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = requireCurrent(reference, request.revision());
        PublicationState before = setting.getState();
        PublicationNote note = note(caller, request.comment());
        rollouts.recordUse(reference.flowId(), reference.environmentId(), note.at());
        settings.delete(setting);
        settings.flush();
        record(setting, before, null, note);
        return responses.toResponse(flow, caller);
    }

    /*
     * Tells before the change whether its expressions will be checked. The change is refused when the revision is no
     * longer the same, so the answer stays right without a lock.
     */
    @Transactional(readOnly = true)
    public boolean mayStartVersion(SettingReference reference, UpdateSettingRequest request) {
        PublicationState requested = PublicationMapper.toState(request);
        return requested.enabled()
                && settings.findByIdAndFlowIdAndEnvironmentId(
                                reference.settingId(), reference.flowId(), reference.environmentId())
                        .filter(setting -> setting.getRevision() == request.revision())
                        .map(FlowSetting::getState)
                        .filter(current -> !PublicationCheckService.startsVersion(current, requested))
                        .isEmpty();
    }

    private Flow lock(long flowId, long environmentId, Caller caller) {
        // The shared lock stops the environment from becoming protected until the change commits.
        Environment environment = environments
                .findByIdForShare(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment"));
        return flowLocks.lockForChange(flowId, environment.getPublishingLevel(), caller);
    }

    private FlowSetting requireCurrent(SettingReference reference, long revision) {
        FlowSetting setting = settings.findByIdAndFlowIdAndEnvironmentId(
                        reference.settingId(), reference.flowId(), reference.environmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Setting"));
        if (setting.getRevision() != revision) {
            throw new StaleEditException("The setting was changed by someone else");
        }
        return setting;
    }

    private PublicationNote note(Caller caller, @Nullable String comment) {
        return new PublicationNote(caller.userId(), caller.agentTokenId(), databaseClock.now(), comment);
    }

    private void record(
            FlowSetting setting,
            @Nullable PublicationState before,
            @Nullable PublicationState after,
            PublicationNote note) {
        rollouts.recordUse(setting.getFlowId(), setting.getEnvironmentId(), note.at());
        audit.recordPublication(publications.save(new FlowPublication(setting, before, after, note)));
        log.info(
                "User {} changed setting {} of flow {} in environment {} from {} to {}",
                note.actorId(),
                setting.getId(),
                setting.getFlowId(),
                setting.getEnvironmentId(),
                before,
                after);
    }
}
