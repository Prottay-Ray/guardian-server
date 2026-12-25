package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AgentTokenStatus;
import io.github.prottayray.guardian.server.mapper.AgentTokenMapper;
import io.github.prottayray.guardian.server.mapper.ProjectMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectSummaryResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentTokenResponseAssembler {

    private final AppUserRepository users;
    private final ProjectRepository projects;
    private final ActorNameService actorNames;
    private final SignInPolicyService policy;
    private final Clock clock;

    public AgentTokenResponse toResponse(AgentToken token) {
        return forTokens(List.of(token)).apply(token);
    }

    public Function<AgentToken, AgentTokenResponse> forTokens(List<AgentToken> rows) {
        Set<Long> userIds = rows.stream().map(AgentToken::getUserId).collect(Collectors.toSet());
        Set<Long> projectIds =
                rows.stream().flatMap(row -> row.getProjectIds().stream()).collect(Collectors.toSet());
        Map<Long, AppUser> owners =
                users.findAllById(userIds).stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<Long, ProjectSummaryResponse> projectsById = projects.findAllById(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, ProjectMapper::toSummary));
        ActorNames names = actorNames.find(rows, row -> Stream.of(row.getRevokedBy()));
        log.debug("Loaded what belongs to {} agent tokens", rows.size());
        Instant now = clock.instant();
        return token -> {
            AppUser owner = owners.get(token.getUserId());
            return AgentTokenMapper.toResponse(token, owner, statusOf(token, owner, now), projectsById, names);
        };
    }

    private AgentTokenStatus statusOf(AgentToken token, AppUser owner, Instant now) {
        if (token.isRevoked()) {
            return AgentTokenStatus.REVOKED;
        }
        if (token.isExpiredAt(now)) {
            return AgentTokenStatus.EXPIRED;
        }
        if (!token.belongsTo(owner)) {
            return AgentTokenStatus.ACCOUNT_CHANGED;
        }
        return policy.mustSignInAgain(owner) ? AgentTokenStatus.SIGN_IN_NEEDED : AgentTokenStatus.ACTIVE;
    }
}
