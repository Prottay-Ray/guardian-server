package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.SystemPart;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.AuditOrigin;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.StartVersionRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Ends the wait of a setting with the start of its version.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class VersionStartService {

    private final SettingChangeService changes;
    private final FlowRepository flows;
    private final FlowSettingRepository settings;
    private final FlowVersionRepository versions;
    private final RolloutService rollouts;
    private final FlowResponseAssembler responses;
    private final DatabaseClockRepository databaseClock;
    private final AuditService audit;

    // Several servers can try it at once. The first one that locks the flow wins, and the others do not wait for it.
    public boolean startReady(SettingReference reference, long revision) {
        if (flows.findByIdForUpdateIfFree(reference.flowId())
                .filter(flow -> !flow.isArchived())
                .isEmpty()) {
            return false;
        }
        FlowSetting setting = settings.findByIdAndFlowIdAndEnvironmentId(
                        reference.settingId(), reference.flowId(), reference.environmentId())
                .filter(found -> found.isWaiting() && found.getRevision() == revision)
                .orElse(null);
        if (setting == null) {
            return false;
        }
        start(setting);
        audit.record(
                entry(AuditAction.VERSION_STARTED, setting),
                AuditOrigin.current().bySystem(SystemPart.VERSION_START));
        log.info(
                "Started version {} of flow {}, setting {}",
                setting.getFlowVersionId(),
                setting.getFlowId(),
                setting.getId());
        return true;
    }

    public FlowResponse startAnyway(SettingReference reference, StartVersionRequest request, Caller caller) {
        caller.requirePerson();
        Flow flow = changes.lock(reference.flowId(), reference.environmentId(), caller);
        FlowSetting setting = changes.requireCurrent(reference, request.revision());
        if (setting.isWaiting()) {
            start(setting);
            audit.record(entry(AuditAction.VERSION_STARTED_ANYWAY, setting));
            log.info("User {} started setting {} of flow {}", caller.userId(), setting.getId(), flow.getId());
        }
        return responses.toResponse(flow, caller);
    }

    private void start(FlowSetting setting) {
        Instant now = databaseClock.now();
        rollouts.recordUse(setting.getFlowId(), setting.getEnvironmentId(), now);
        setting.startVersion(now);
        settings.saveAndFlush(setting);
        rollouts.recordUse(setting.getFlowId(), setting.getEnvironmentId(), now);
    }

    private AuditEntry entry(AuditAction action, FlowSetting setting) {
        return AuditEntry.of(action, setting.getFlowId())
                .inEnvironment(setting.getEnvironmentId())
                .changing(
                        Map.of(),
                        AuditMapper.describeStart(setting, versions.findNumbers(List.of(setting.getFlowVersionId()))));
    }
}
