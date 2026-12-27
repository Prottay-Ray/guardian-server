package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.mapper.PublicationMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.PublicationNote;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.RemoveSettingRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class FlowPublicationService {

    private final SettingChangeService changes;
    private final FlowSettingRepository settings;
    private final PublicationCheckService checks;
    private final FlowResponseAssembler responses;
    private final RolloutService rollouts;
    private final AuditService audit;

    public FlowResponse publish(long flowId, long environmentId, PublishRequest request, Caller caller) {
        Flow flow = changes.lock(flowId, environmentId, caller);
        PublicationState state = PublicationMapper.toState(request);
        checks.requireAllowed(flow, environmentId, null, state);
        PublicationNote note = changes.note(caller, request.comment());
        FlowSetting setting = settings.saveAndFlush(new FlowSetting(
                flowId, environmentId, state, rollouts.plan(flowId, environmentId, null, state, note.at()), note));
        audit.recordPublication(AuditAction.SETTING_CREATED, changes.record(setting, null, state, note));
        return responses.toResponse(flow, caller);
    }

    public FlowResponse update(SettingReference reference, UpdateSettingRequest request, Caller caller) {
        Flow flow = changes.lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = changes.requireCurrent(reference, request.revision());
        PublicationState before = setting.getState();
        PublicationState after = PublicationMapper.toState(request);
        if (after.equals(before)) {
            log.info("Setting {} of flow {} already has the requested state", setting.getId(), flow.getId());
            return responses.toResponse(flow, caller);
        }
        checks.requireAllowed(flow, reference.environmentId(), setting, after);
        PublicationNote note = changes.note(caller, request.comment());
        setting.change(after, rollouts.plan(flow.getId(), reference.environmentId(), setting, after, note.at()), note);
        settings.saveAndFlush(setting);
        audit.recordPublication(AuditAction.SETTING_UPDATED, changes.record(setting, before, after, note));
        return responses.toResponse(flow, caller);
    }

    public FlowResponse remove(SettingReference reference, RemoveSettingRequest request, Caller caller) {
        Flow flow = changes.lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = changes.requireCurrent(reference, request.revision());
        PublicationState before = setting.getState();
        PublicationNote note = changes.note(caller, request.comment());
        rollouts.recordUse(reference.flowId(), reference.environmentId(), note.at());
        settings.delete(setting);
        settings.flush();
        audit.recordPublication(AuditAction.SETTING_REMOVED, changes.record(setting, before, null, note));
        return responses.toResponse(flow, caller);
    }
}
