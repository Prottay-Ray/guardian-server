package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.FlowHealthResponse;
import io.github.prottayray.guardian.server.responsedto.FlowListItemResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.responsedto.VersionSummaryResponse;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class FlowMapper {

    private FlowMapper() {}

    public static FlowResponse toResponse(
            Flow flow,
            ProjectSummaryResponse project,
            AccessLevel accessLevel,
            FlowVersion newest,
            List<FlowSettingResponse> settings) {
        return new FlowResponse(
                flow.getId(),
                flow.getName(),
                flow.getDescription(),
                flow.getStatus(),
                project,
                accessLevel,
                toSummary(newest),
                settings,
                flow.getCreatedAt(),
                flow.getModifiedAt());
    }

    public static FlowListItemResponse toListItem(FlowResponse flow, @Nullable List<FlowHealthResponse> health) {
        return new FlowListItemResponse(
                flow.id(),
                flow.name(),
                flow.description(),
                flow.status(),
                flow.project(),
                flow.accessLevel(),
                flow.newestVersion(),
                flow.settings(),
                flow.createdAt(),
                flow.modifiedAt(),
                health);
    }

    public static VersionResponse toResponse(FlowVersion version, ActorNames names) {
        return new VersionResponse(
                version.getId(),
                version.isFinalized() ? version.getRandomId() : null,
                version.getFlowId(),
                version.getVersion(),
                version.getRevision(),
                version.getStatus(),
                version.isContextPropagationEnabled(),
                version.isSharesRequests(),
                version.getCreatedBy(),
                names.of(version.getCreatedBy()),
                version.getModifiedBy(),
                names.of(version.getModifiedBy()),
                AgentMapper.toResponse(version.getModifiedByAgentId(), names),
                AgentMapper.toResponse(version.getLastAgentId(), names),
                version.getCreatedAt(),
                version.getModifiedAt());
    }

    private static VersionSummaryResponse toSummary(FlowVersion version) {
        return new VersionSummaryResponse(
                version.getId(), version.getVersion(), version.getStatus(), version.getModifiedAt());
    }
}
