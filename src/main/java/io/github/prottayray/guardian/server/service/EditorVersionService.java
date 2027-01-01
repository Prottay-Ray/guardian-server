package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.FlowTarget;
import io.github.prottayray.guardian.server.model.VersionContent;
import io.github.prottayray.guardian.server.repository.AdvisoryLockRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorVersionService {

    private static final int FIRST_VERSION = 1;

    private final AdvisoryLockRepository advisoryLocks;
    private final FlowRepository flows;
    private final FlowLockService flowLocks;
    private final FlowVersionRepository versions;
    private final FlowVersionWriter versionWriter;
    private final AuditService audit;

    // Repeating a save returns the version written the first time, even if Redis missed that save.
    @Transactional
    public FlowVersion persist(EditorSession session, FlowVersionStatus status, Caller caller) {
        advisoryLocks.lockUntilCommit(session.id().toString());
        FlowVersion written = versions.findBySavedBySessionId(session.id()).orElse(null);
        VersionContent content = session.toContent(status, caller.agentTokenId());
        if (written != null) {
            if (isAlreadyApplied(written, content)) {
                return written;
            }
            flowLocks.lockForSaving(written.getFlowId(), caller);
            return update(written.getFlowId(), written, session, content);
        }
        Long flowId = session.flow().id();
        if (flowId == null) {
            return createFlow(session.flow(), content);
        }
        flowLocks.lockForSaving(flowId, caller);
        return update(flowId, null, session, content);
    }

    private FlowVersion createFlow(FlowTarget target, VersionContent content) {
        Flow flow = flows.save(new Flow(target.projectId(), target.name(), target.description()));
        audit.recordChange(AuditAction.FLOW_CREATED, flow.getId(), Map.of(), AuditMapper.describe(flow));
        log.info("Created flow {}", flow.getId());
        return versionWriter.create(flow.getId(), FIRST_VERSION, content);
    }

    private FlowVersion update(
            long flowId, @Nullable FlowVersion written, EditorSession session, VersionContent content) {
        FlowVersion latest = versions.findFirstByFlowIdOrderByVersionDesc(flowId)
                .orElseThrow(() -> new StaleEditException("The flow has no versions"));
        requireNoNewerVersion(latest, written, session.base());
        FlowVersion base = written == null ? requireUnchangedBase(flowId, session.base()) : written;
        return base.isFinalized()
                ? versionWriter.create(flowId, latest.getVersion() + 1, content)
                : versionWriter.replace(base, content);
    }

    private FlowVersion requireUnchangedBase(long flowId, @Nullable EditedVersion base) {
        // A session gets its flow and its base together.
        Objects.requireNonNull(base);
        FlowVersion version = versions.findByIdAndFlowId(base.id(), flowId)
                .orElseThrow(() -> new StaleEditException("The version being edited was deleted"));
        if (!version.isFinalized() && version.getRevision() != base.revision()) {
            throw new StaleEditException("The draft was changed by another session");
        }
        return version;
    }

    private static void requireNoNewerVersion(
            FlowVersion latest, @Nullable FlowVersion written, @Nullable EditedVersion base) {
        boolean isWritten = written != null && latest.getId().equals(written.getId());
        boolean isKnown = base != null && latest.getId() == base.latestVersionId();
        if (!isWritten && !isKnown) {
            throw new StaleEditException("A newer version of the flow was created");
        }
    }

    private static boolean isAlreadyApplied(FlowVersion written, VersionContent content) {
        boolean sameRevision = Long.valueOf(content.editRevision()).equals(written.getSavedEditRevision());
        if (written.isFinalized() && !sameRevision) {
            throw new StaleEditException("This session already finalized its version");
        }
        return sameRevision && (written.isFinalized() || written.getStatus() == content.status());
    }
}
