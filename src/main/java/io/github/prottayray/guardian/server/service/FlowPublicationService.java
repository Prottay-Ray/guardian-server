package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class FlowPublicationService {

    private final FlowRepository flows;
    private final FlowVersionRepository versions;
    private final FlowPublicationRepository publications;
    private final FlowGraphReader graphReader;
    private final FlowValidationService validationService;
    private final Clock clock;

    @Transactional
    public FlowResponse publish(long flowId, long versionId, long actorId) {
        Flow flow = flows.findByIdForUpdate(flowId).orElseThrow(() -> new ResourceNotFoundException("Flow"));
        FlowVersion version = versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        requirePublishable(flow, version);
        if (version.getId().equals(flow.getPublishedVersionId())) {
            log.info("Version {} of flow {} is already published", versionId, flowId);
            return FlowMapper.toResponse(flow);
        }
        validationService.requirePublishable(graphReader.read(version));
        FlowPublication publication = publications.save(flow.publish(versionId, actorId, clock.instant()));
        log.info(
                "User {} published version {} of flow {}, replacing {}",
                actorId,
                versionId,
                flowId,
                publication.getPreviousVersionId());
        return FlowMapper.toResponse(flows.saveAndFlush(flow));
    }

    private static void requirePublishable(Flow flow, FlowVersion version) {
        if (!version.isFinalized()) {
            throw new ApiException(ErrorCode.VERSION_NOT_FINALIZED, "Only a finalized version can be published");
        }
        if (!flow.isActive()) {
            throw new ApiException(ErrorCode.CONFLICT, "The flow is inactive");
        }
    }
}
