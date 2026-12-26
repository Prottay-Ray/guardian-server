package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.AgentTokenStatus;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;

public final class AgentTokenMapper {

    private AgentTokenMapper() {}

    public static AgentTokenResponse toResponse(
            AgentToken token,
            AppUser owner,
            AgentTokenStatus status,
            Map<Long, ProjectSummaryResponse> projects,
            ActorNames names) {
        return new AgentTokenResponse(
                token.getId(),
                token.getName(),
                owner.getId(),
                owner.getDisplayName(),
                status,
                token.isReadOnly(),
                token.isAllProjects(),
                token.getProjectIds().stream()
                        .map(projects::get)
                        .filter(Objects::nonNull)
                        .sorted(Comparator.comparing(ProjectSummaryResponse::name))
                        .toList(),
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
                names.of(token.getRevokedBy()));
    }
}
