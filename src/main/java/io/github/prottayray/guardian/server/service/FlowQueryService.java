package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.VersionDiffMapper;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDetailResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDiffResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Repeatable read, because one response combines several queries that must see the same state.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FlowQueryService {

    private static final String FLOW_RESOURCE = "Flow";

    private final FlowRepository flows;
    private final FlowVersionRepository versions;
    private final FlowPublicationRepository publications;
    private final FlowGraphReader graphReader;
    private final FlowResponseAssembler responses;

    public CursorPageResponse<FlowResponse> list(CursorPageRequest page) {
        List<Flow> rows = flows.findByIdGreaterThanOrderByIdAsc(page.idAfterCursor(), page.fetchLimit());
        log.debug("Listed {} flows", rows.size());
        return CursorPageResponse.of(rows, page, Flow::getId, responses.forFlows(rows));
    }

    public FlowResponse get(long flowId) {
        return flows.findById(flowId)
                .map(responses::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(FLOW_RESOURCE));
    }

    public CursorPageResponse<VersionResponse> listVersions(long flowId, CursorPageRequest page) {
        requireFlow(flowId);
        List<FlowVersion> rows =
                versions.findByFlowIdAndIdLessThanOrderByIdDesc(flowId, page.idBeforeCursor(), page.fetchLimit());
        return CursorPageResponse.of(rows, page, FlowVersion::getId, responses.forVersions(rows));
    }

    public CursorPageResponse<PublicationResponse> listPublications(long flowId, CursorPageRequest page) {
        requireFlow(flowId);
        List<FlowPublication> rows =
                publications.findByFlowIdAndIdLessThanOrderByIdDesc(flowId, page.idBeforeCursor(), page.fetchLimit());
        return CursorPageResponse.of(rows, page, FlowPublication::getId, responses.forPublications(rows));
    }

    public VersionDetailResponse getVersion(long flowId, long versionId) {
        FlowVersion version = requireVersion(flowId, versionId);
        return new VersionDetailResponse(responses.toResponse(version), graphReader.read(version));
    }

    public VersionDiffResponse diff(long flowId, long fromVersionId, long toVersionId) {
        log.debug("Comparing versions {} and {} of flow {}", fromVersionId, toVersionId, flowId);
        return VersionDiffMapper.toDiff(
                graphReader.read(requireVersion(flowId, fromVersionId)),
                graphReader.read(requireVersion(flowId, toVersionId)));
    }

    private void requireFlow(long flowId) {
        if (!flows.existsById(flowId)) {
            throw new ResourceNotFoundException(FLOW_RESOURCE);
        }
    }

    private FlowVersion requireVersion(long flowId, long versionId) {
        return versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
    }
}
