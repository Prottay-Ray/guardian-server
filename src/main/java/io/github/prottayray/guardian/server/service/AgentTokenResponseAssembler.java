package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AgentToken;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.Project;
import io.github.prottayray.guardian.server.enums.AgentTokenStatus;
import io.github.prottayray.guardian.server.mapper.AgentTokenMapper;
import io.github.prottayray.guardian.server.model.AgentTokenNames;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowName;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectRepository;
import io.github.prottayray.guardian.server.responsedto.AgentTokenResponse;
import io.github.prottayray.guardian.server.util.Lookup;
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
    private final FlowRepository flows;
    private final AccessLevelService levels;
    private final ActorNameService actorNames;
    private final SignInPolicyService policy;
    private final Clock clock;

    public AgentTokenResponse toResponse(AgentToken token, Caller reader) {
        return forTokens(List.of(token), reader).apply(token);
    }

    public Function<AgentToken, AgentTokenResponse> forTokens(List<AgentToken> rows, Caller reader) {
        Set<Long> userIds = rows.stream().map(AgentToken::getUserId).collect(Collectors.toSet());
        Map<Long, AppUser> owners =
                users.findAllById(userIds).stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
        AgentTokenNames names = findNames(rows, reader);
        log.debug("Loaded what belongs to {} agent tokens", rows.size());
        Instant now = clock.instant();
        return token -> {
            AppUser owner = Lookup.require(owners, token.getUserId());
            return AgentTokenMapper.toResponse(token, owner, statusOf(token, owner, now), names);
        };
    }

    // Somebody can lose a project or a flow after they created a token for it, and must not learn its name of today.
    private AgentTokenNames findNames(List<AgentToken> rows, Caller reader) {
        List<Flow> chosen = flows.findAllById(rows.stream()
                .flatMap(row -> row.getReach().getFlowIds().stream())
                .collect(Collectors.toSet()));
        Set<Long> visibleIds = levels.onFlows(chosen, reader).keySet();
        List<Flow> visible = chosen.stream()
                .filter(flow -> visibleIds.contains(flow.getId()))
                .toList();
        Set<Long> chosenProjectIds = rows.stream()
                .flatMap(row -> row.getReach().getProjectIds().stream())
                .collect(Collectors.toSet());
        Set<Long> projectIds = Stream.concat(
                        levels.onProjects(chosenProjectIds, reader).keySet().stream(),
                        visible.stream().map(Flow::getProjectId))
                .collect(Collectors.toSet());
        Map<Long, String> projectNames =
                projects.findAllById(projectIds).stream().collect(Collectors.toMap(Project::getId, Project::getName));
        return new AgentTokenNames(
                actorNames.find(rows, row -> Stream.of(row.getRevokedBy())),
                projectNames,
                visible.stream()
                        .collect(Collectors.toMap(
                                Flow::getId,
                                flow -> new FlowName(
                                        flow.getName(),
                                        flow.getProjectId(),
                                        Lookup.require(projectNames, flow.getProjectId())))));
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
