package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.VersionDiffMapper;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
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
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Repeatable read, because one response combines several queries that must see the same state.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FlowQueryService {

    private final AccessService access;
    private final FlowVersionRepository versions;
    private final FlowPublicationRepository publications;
    private final FlowGraphReader graphReader;
    private final FlowResponseAssembler responses;
    private final VersionResponseAssembler versionResponses;
    private final PublicationResponseAssembler publicationResponses;

    public FlowResponse get(long flowId, SessionIdentity caller) {
        return responses.toResponse(access.requireFlow(flowId, AccessLevel.VIEWER, caller), caller);
    }

    public CursorPageResponse<VersionResponse> listVersions(
            long flowId, CursorPageRequest page, SessionIdentity caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        List<FlowVersion> rows =
                versions.findByFlowIdAndIdLessThanOrderByIdDesc(flowId, page.idBeforeCursor(), page.fetchLimit());
        return CursorPageResponse.of(rows, page, FlowVersion::getId, versionResponses.forVersions(rows));
    }

    public CursorPageResponse<PublicationResponse> listPublications(
            long flowId, @Nullable Long environmentId, CursorPageRequest page, SessionIdentity caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        List<FlowPublication> rows =
                publications.findPage(flowId, environmentId, page.idBeforeCursor(), page.fetchLimit());
        return CursorPageResponse.of(rows, page, FlowPublication::getId, publicationResponses.forPublications(rows));
    }

    public VersionDetailResponse getVersion(long flowId, long versionId, SessionIdentity caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        FlowVersion version = requireVersion(flowId, versionId);
        return new VersionDetailResponse(versionResponses.toResponse(version), graphReader.read(version));
    }

    public VersionDiffResponse diff(long flowId, long fromVersionId, long toVersionId, SessionIdentity caller) {
        access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        log.debug("Comparing versions {} and {} of flow {}", fromVersionId, toVersionId, flowId);
        return VersionDiffMapper.toDiff(
                graphReader.read(requireVersion(flowId, fromVersionId)),
                graphReader.read(requireVersion(flowId, toVersionId)));
    }

    private FlowVersion requireVersion(long flowId, long versionId) {
        return versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
    }
}
