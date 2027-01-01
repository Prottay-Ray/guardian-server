package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.PublicationNote;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.requestdto.CancelPublicationRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PublicationCancelService {

    private final SettingChangeService changes;
    private final FlowSettingRepository settings;
    private final FlowPublicationRepository publications;
    private final PublicationCheckService checks;
    private final RolloutService rollouts;
    private final FlowResponseAssembler responses;
    private final AuditService audit;

    public FlowResponse cancel(SettingReference reference, CancelPublicationRequest request, Caller caller) {
        caller.requirePerson();
        Flow flow = changes.lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = changes.requireCurrent(reference, request.revision());
        if (!setting.isWaiting()) {
            throw new ApiException(
                    ErrorCode.ALREADY_STARTED, "The version has started. To go back, publish the one from before");
        }
        PublicationNote note = changes.note(caller, request.comment());
        PublicationState before = setting.getState();
        PublicationState after = findStateBefore(setting);
        if (after == null) {
            rollouts.recordUse(reference.flowId(), reference.environmentId(), note.at());
            settings.delete(setting);
        } else {
            long environmentId = reference.environmentId();
            checks.requireReturn(
                    flow, environmentId, setting, after, rollouts.isRunning(flow.getId(), environmentId, after));
            setting.cancel(after, rollouts.planReturn(flow.getId(), environmentId, setting, after, note.at()), note);
            settings.save(setting);
        }
        settings.flush();
        audit.recordPublication(AuditAction.PUBLICATION_CANCELLED, changes.record(setting, before, after, note));
        log.info("User {} cancelled setting {} of flow {}", caller.userId(), setting.getId(), flow.getId());
        return responses.toResponse(flow, caller);
    }

    private @Nullable PublicationState findStateBefore(FlowSetting setting) {
        FlowPublication began = Optional.ofNullable(setting.getStart().waitingPublicationId())
                .flatMap(publications::findById)
                .orElseThrow();
        return began.findStateToRestore(setting.getState());
    }
}
