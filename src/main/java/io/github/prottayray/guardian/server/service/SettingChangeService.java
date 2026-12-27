package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.PublicationNote;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// What every change of a setting begins and ends with: the locks and the rights, and the entry in the history.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class SettingChangeService {

    private final FlowLockService flowLocks;
    private final EnvironmentRepository environments;
    private final FlowSettingRepository settings;
    private final FlowPublicationRepository publications;
    private final RolloutService rollouts;
    private final DatabaseClockRepository databaseClock;

    public Flow lock(long flowId, long environmentId, Caller caller) {
        // The shared lock stops the environment from becoming protected until the change commits.
        Environment environment = environments
                .findByIdForShare(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment"));
        return flowLocks.lockForChange(flowId, environment.getPublishingLevel(), caller);
    }

    public FlowSetting requireCurrent(SettingReference reference, long revision) {
        FlowSetting setting = settings.findByIdAndFlowIdAndEnvironmentId(
                        reference.settingId(), reference.flowId(), reference.environmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Setting"));
        if (setting.getRevision() != revision) {
            throw new StaleEditException("The setting was changed by someone else");
        }
        return setting;
    }

    public PublicationNote note(Caller caller, @Nullable String comment) {
        return new PublicationNote(caller.userId(), caller.agentTokenId(), databaseClock.now(), comment);
    }

    // There is no state before a new setting, and none after a removed one.
    public FlowPublication record(
            FlowSetting setting,
            @Nullable PublicationState before,
            @Nullable PublicationState after,
            PublicationNote note) {
        rollouts.recordUse(setting.getFlowId(), setting.getEnvironmentId(), note.at());
        FlowPublication publication = publications.save(new FlowPublication(setting, before, after, note));
        if (after != null) {
            setting.beganWith(publication.getId());
        }
        log.info(
                "User {} changed setting {} of flow {} in environment {} from {} to {}",
                note.actorId(),
                setting.getId(),
                setting.getFlowId(),
                setting.getEnvironmentId(),
                before,
                after);
        return publication;
    }
}
