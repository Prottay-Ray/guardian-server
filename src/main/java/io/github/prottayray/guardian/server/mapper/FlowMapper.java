package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;

public final class FlowMapper {

    private FlowMapper() {}

    public static FlowResponse toResponse(Flow flow) {
        return new FlowResponse(
                flow.getId(),
                flow.getName(),
                flow.getDescription(),
                flow.getStatus(),
                flow.getPublishedVersionId(),
                flow.getPublishedBy(),
                flow.getPublishedAt(),
                flow.getCreatedAt(),
                flow.getModifiedAt());
    }

    public static VersionResponse toResponse(FlowVersion version) {
        return new VersionResponse(
                version.getId(),
                version.getFlowId(),
                version.getVersion(),
                version.getRevision(),
                version.getStatus(),
                version.isContextPropagationEnabled(),
                version.getEnforcementMode(),
                version.getCreatedBy(),
                version.getModifiedBy(),
                version.getCreatedAt(),
                version.getModifiedAt());
    }

    public static PublicationResponse toResponse(FlowPublication publication) {
        return new PublicationResponse(
                publication.getId(),
                publication.getFlowVersionId(),
                publication.getPreviousVersionId(),
                publication.getPublishedBy(),
                publication.getPublishedAt());
    }
}
