package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.UpdateFlowRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.Optional;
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
    private final FlowGraphReader graphReader;
    private final FlowVersionWriter versionWriter;
    private final FlowValidationService validationService;

    public FlowResponse update(long flowId, UpdateFlowRequest request) {
        Flow flow = lockFlow(flowId);
        boolean reactivated = request.status() == EntityStatus.ACTIVE && !flow.isActive();
        if (reactivated && flow.getPublishedVersionId() != null) {
            FlowVersion published = requireVersion(flowId, flow.getPublishedVersionId());
            validationService.requirePublishable(graphReader.read(published));
        }
        Optional.ofNullable(request.name()).ifPresent(flow::rename);
        Optional.ofNullable(request.description()).ifPresent(flow::describe);
        Optional.ofNullable(request.status()).ifPresent(flow::changeStatus);
        log.info("Updated flow {}: status {}", flowId, flow.getStatus());
        return FlowMapper.toResponse(flows.saveAndFlush(flow));
    }

    public void deleteDraft(long flowId, long versionId) {
        Flow flow = lockFlow(flowId);
        versionWriter.delete(requireVersion(flowId, versionId));
        if (!versions.existsByFlowId(flowId)) {
            flows.delete(flow);
            log.info("Deleted flow {} with its only version", flowId);
        }
    }

    private Flow lockFlow(long flowId) {
        return flows.findByIdForUpdate(flowId).orElseThrow(() -> new ResourceNotFoundException("Flow"));
    }

    private FlowVersion requireVersion(long flowId, long versionId) {
        return versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
    }
}
