package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.responsedto.VersionSummaryResponse;

public final class FlowMapper {

    private FlowMapper() {}

    // The published version is null until the flow is published for the first time.
    public static FlowResponse toResponse(Flow flow, FlowVersion published, FlowVersion newest, ActorNames names) {
        return new FlowResponse(
                flow.getId(),
                flow.getName(),
                flow.getDescription(),
                flow.getStatus(),
                flow.getPublishedVersionId(),
                published == null ? null : published.getVersion(),
                toSummary(newest),
                flow.getPublishedBy(),
                names.of(flow.getPublishedBy()),
                flow.getPublishedAt(),
                flow.getCreatedAt(),
                flow.getModifiedAt());
    }

    public static VersionResponse toResponse(FlowVersion version, ActorNames names) {
        return new VersionResponse(
                version.getId(),
                version.getFlowId(),
                version.getVersion(),
                version.getRevision(),
                version.getStatus(),
                version.isContextPropagationEnabled(),
                version.getEnforcementMode(),
                version.getCreatedBy(),
                names.of(version.getCreatedBy()),
                version.getModifiedBy(),
                names.of(version.getModifiedBy()),
                version.getCreatedAt(),
                version.getModifiedAt());
    }

    public static PublicationResponse toResponse(FlowPublication publication, ActorNames names) {
        return new PublicationResponse(
                publication.getId(),
                publication.getFlowVersionId(),
                publication.getPreviousVersionId(),
                publication.getPublishedBy(),
                names.of(publication.getPublishedBy()),
                publication.getPublishedAt());
    }

    private static VersionSummaryResponse toSummary(FlowVersion version) {
        return new VersionSummaryResponse(
                version.getId(), version.getVersion(), version.getStatus(), version.getModifiedAt());
    }
}
