package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AgentTokenStatus;
import io.github.prottayray.guardian.server.model.AgentTokenNames;
import io.github.prottayray.guardian.server.model.FlowName;
import io.github.prottayray.guardian.server.responsedto.AgentTokenFlowResponse;
import io.github.prottayray.guardian.server.responsedto.AgentTokenProjectResponse;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class AgentTokenMapper {

    private AgentTokenMapper() {}

    public static AgentTokenResponse toResponse(
            AgentToken token, AppUser owner, AgentTokenStatus status, AgentTokenNames names) {
        return new AgentTokenResponse(
                token.getId(),
                token.getName(),
                owner.getId(),
                owner.getDisplayName(),
                status,
                token.isReadOnly(),
                token.isReadsAuditLog(),
                token.getReach().isAllFlows(),
                toProjects(token, names),
                toFlows(token, names),
                token.isRenewable(),
                token.clientName(),
                token.getCreatedAt(),
                token.getExpiresAt(),
                token.getLastUsedAt(),
                token.getLastUsedAddress() == null
                        ? null
                        : token.getLastUsedAddress().getHostAddress(),
                token.getRevokedAt(),
                token.getRevokedBy(),
                names.actors().of(token.getRevokedBy()));
    }

    // Those without a name come last, here and among the flows.
    private static List<AgentTokenProjectResponse> toProjects(AgentToken token, AgentTokenNames names) {
        return token.getReach().getProjectIds().stream()
                .map(id -> new AgentTokenProjectResponse(id, names.projects().get(id)))
                .sorted(Comparator.comparing(
                                AgentTokenProjectResponse::name, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AgentTokenProjectResponse::id))
                .toList();
    }

    private static List<AgentTokenFlowResponse> toFlows(AgentToken token, AgentTokenNames names) {
        return token.getReach().getFlowIds().stream()
                .map(id -> toFlow(id, names.flows().get(id)))
                .sorted(Comparator.comparing(
                                AgentTokenFlowResponse::name, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AgentTokenFlowResponse::id))
                .toList();
    }

    private static AgentTokenFlowResponse toFlow(long id, @Nullable FlowName flow) {
        return flow == null
                ? new AgentTokenFlowResponse(id, null, null)
                : new AgentTokenFlowResponse(
                        id, flow.name(), new ProjectSummaryResponse(flow.projectId(), flow.projectName()));
    }
}
