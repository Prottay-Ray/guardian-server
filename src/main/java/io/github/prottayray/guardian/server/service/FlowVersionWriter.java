package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.StageMapper;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.LongestRun;
import io.github.prottayray.guardian.server.model.VersionContent;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.StageConnectorRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/*
 * The only component that writes versions and their graphs, which keeps finalized versions immutable.
 * Callers must hold the lock on the flow row.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class FlowVersionWriter {

    private final FlowVersionRepository versions;
    private final StageRepository stages;
    private final StageConnectorRepository connectors;
    private final AuditService audit;

    public FlowVersion create(long flowId, int number, VersionContent content) {
        FlowVersion version = write(new FlowVersion(flowId, number, content), content);
        record(version);
        log.info("Created version {} of flow {} as {}", number, flowId, version.getStatus());
        return version;
    }

    public FlowVersion replace(FlowVersion version, VersionContent content) {
        requireDraft(version);
        version.revise(content);
        stages.deleteByVersion(version.getId());
        FlowVersion saved = write(version, content);
        record(saved);
        log.info("Updated flow version {} to revision {} as {}", saved.getId(), saved.getRevision(), saved.getStatus());
        return saved;
    }

    public void delete(FlowVersion version) {
        requireDraft(version);
        versions.delete(version);
        versions.flush();
        log.info("Deleted draft version {} of flow {}", version.getVersion(), version.getFlowId());
    }

    private void record(FlowVersion version) {
        AuditAction action = version.isFinalized() ? AuditAction.VERSION_FINALIZED : AuditAction.DRAFT_SAVED;
        audit.record(action, version.getFlowId(), "version", null, version.getVersion());
    }

    // The database rejects changes to the graph of a finalized version, so the status changes last.
    private FlowVersion write(FlowVersion version, VersionContent content) {
        FlowVersion draft = versions.saveAndFlush(version);
        writeGraph(draft.getId(), content.graph());
        if (content.status() == FlowVersionStatus.FINALIZED) {
            draft.finish(LongestRun.millisOf(content.graph()));
        }
        return versions.saveAndFlush(draft);
    }

    private void writeGraph(long versionId, FlowGraph graph) {
        List<Stage> rows = graph.stages().stream()
                .map(node -> StageMapper.toEntity(node, versionId))
                .toList();
        Map<UUID, Long> ids =
                stages.saveAllAndFlush(rows).stream().collect(Collectors.toMap(Stage::getStageKey, Stage::getId));
        connectors.saveAllAndFlush(graph.connectors().stream()
                .map(connector -> new StageConnector(
                        Lookup.require(ids, connector.fromStageKey()),
                        Lookup.require(ids, connector.toStageKey()),
                        versionId))
                .toList());
    }

    private static void requireDraft(FlowVersion version) {
        if (version.isFinalized()) {
            throw new ApiException(ErrorCode.VERSION_NOT_DRAFT, "A finalized version cannot be changed or deleted");
        }
    }
}
