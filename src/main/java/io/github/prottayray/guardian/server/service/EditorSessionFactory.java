package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.FlowTarget;
import io.github.prottayray.guardian.server.properties.EditorProperties;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorSessionFactory {

    private static final String VERSION_RESOURCE = "Flow version";

    private final AccessService access;
    private final FlowVersionRepository versions;
    private final FlowGraphReader graphReader;
    private final EditorProperties properties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public EditorSession create(OpenSessionRequest request, Caller caller) {
        log.debug("Preparing an editing session for flow {}", request.flowId());
        Long flowId = request.flowId();
        return flowId == null ? forNewFlow(request, caller) : forExistingFlow(flowId, request, caller);
    }

    public Instant nextExpiry() {
        return clock.instant().plus(properties.sessionTtl());
    }

    private EditorSession forNewFlow(OpenSessionRequest request, Caller caller) {
        if (request.name() == null || request.projectId() == null || request.baseVersionId() != null) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST, "A new flow needs a name and a project, and cannot have a base version");
        }
        access.requireProject(request.projectId(), AccessLevel.EDITOR, caller);
        FlowTarget target = new FlowTarget(null, request.projectId(), request.name(), request.description());
        return newSession(caller.userId(), target, null, FlowGraph.empty());
    }

    private EditorSession forExistingFlow(long flowId, OpenSessionRequest request, Caller caller) {
        Flow flow = access.requireFlow(flowId, AccessLevel.EDITOR, caller);
        FlowVersion latest = versions.findFirstByFlowIdOrderByVersionDesc(flow.getId())
                .orElseThrow(() -> new ResourceNotFoundException(VERSION_RESOURCE));
        FlowVersion base = request.baseVersionId() == null
                ? latest
                : versions.findByIdAndFlowId(request.baseVersionId(), flow.getId())
                        .orElseThrow(() -> new ResourceNotFoundException(VERSION_RESOURCE));
        FlowTarget target = new FlowTarget(flow.getId(), flow.getProjectId(), flow.getName(), flow.getDescription());
        EditedVersion editedVersion = new EditedVersion(base.getId(), base.getRevision(), latest.getId());
        return newSession(caller.userId(), target, editedVersion, graphReader.read(base));
    }

    private EditorSession newSession(long userId, FlowTarget target, @Nullable EditedVersion base, FlowGraph graph) {
        return new EditorSession(UUID.randomUUID(), userId, target, base, 0, 0L, graph, clock.instant(), nextExpiry());
    }
}
