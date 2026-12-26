package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.EarlierVersionRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.UpdateFlowRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class FlowService {

    private final FlowRepository flows;
    private final FlowVersionRepository versions;
    private final FlowVersionWriter versionWriter;
    private final FlowSettingRepository settings;
    private final ManagedServiceRepository services;
    private final EarlierVersionRepository earlierVersions;
    private final FlowLockService flowLocks;
    private final ProjectLockService projectLocks;
    private final AccessService access;
    private final FlowResponseAssembler responses;
    private final AuditService audit;

    public FlowResponse update(long flowId, UpdateFlowRequest request, Caller caller) {
        AccessLevel needed = request.isManagement() ? AccessLevel.MANAGER : AccessLevel.EDITOR;
        Flow flow = request.status() == FlowStatus.ACTIVE
                ? flowLocks.lock(flowId, needed, caller)
                : flowLocks.lockForChange(flowId, needed, caller);
        if (request.status() == FlowStatus.ARCHIVED) {
            requireSwitchedOff(flowId);
        }
        Map<String, String> before = AuditMapper.describe(flow);
        if (request.projectId() != null && !request.projectId().equals(flow.getProjectId())) {
            move(flow, request.projectId(), caller);
        }
        Optional.ofNullable(request.name()).ifPresent(flow::rename);
        Optional.ofNullable(request.description()).ifPresent(flow::describe);
        Optional.ofNullable(request.status()).ifPresent(flow::changeStatus);
        audit.recordChange(AuditAction.FLOW_UPDATED, flowId, before, AuditMapper.describe(flow));
        log.info("User {} updated flow {}: status {}", caller.userId(), flowId, flow.getStatus());
        return responses.toResponse(flows.saveAndFlush(flow), caller);
    }

    public void deleteDraft(long flowId, long versionId, Caller caller) {
        Flow flow = flowLocks.lockForChange(flowId, AccessLevel.EDITOR, caller);
        FlowVersion draft = requireVersion(flowId, versionId);
        versionWriter.delete(draft);
        audit.record(AuditAction.DRAFT_DELETED, flowId, "version", draft.getVersion(), null);
        if (!versions.existsByFlowId(flowId)) {
            flows.delete(flow);
            audit.recordChange(AuditAction.FLOW_DELETED, flowId, AuditMapper.describe(flow), Map.of());
            log.info("Deleted flow {} with its only version", flowId);
        }
    }

    private void requireSwitchedOff(long flowId) {
        if (settings.existsEnabledByFlow(flowId)) {
            throw new ApiException(
                    ErrorCode.FLOW_PUBLISHED, "Switch the flow off in every environment before archiving it");
        }
    }

    private void move(Flow flow, long projectId, Caller caller) {
        access.requireProjectOf(flow, AccessLevel.MANAGER, caller);
        access.requireProject(projectId, AccessLevel.MANAGER, caller);
        projectLocks.lockAssignments(projectId);
        // Somebody may have to go back to an earlier version, which then needs its services too.
        List<String> missing = Stream.concat(
                        services.findNamesInUseOutsideProject(flow.getId(), projectId).stream(),
                        earlierVersions.findEarlierServicesOutside(flow.getId(), projectId).stream())
                .distinct()
                .sorted()
                .toList();
        if (!missing.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_NOT_IN_PROJECT,
                    "The flow is switched on with services that the other project may not use. Ask an administrator to "
                            + "assign them",
                    Map.of("services", missing));
        }
        log.info(
                "User {} moves flow {} from project {} to {}",
                caller.userId(),
                flow.getId(),
                flow.getProjectId(),
                projectId);
        flow.moveTo(projectId);
    }

    private FlowVersion requireVersion(long flowId, long versionId) {
        return versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
    }
}
