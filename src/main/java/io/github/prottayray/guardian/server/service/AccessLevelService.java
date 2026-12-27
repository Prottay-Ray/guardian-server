package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowMember;
import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowSelection;
import io.github.prottayray.guardian.server.repository.FlowMemberRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Looks up the caller's own levels. Access to a project covers its flows, and the higher level counts.
 * A coding agent has at most the level of its token, and only in the projects and flows that the token covers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessLevelService {

    private final ProjectMemberRepository projectMembers;
    private final FlowMemberRepository flowMembers;
    private final FlowRepository flows;

    // Contains only the projects that the caller can see.
    public Map<Long, AccessLevel> onProjects(Collection<Long> projectIds, Caller caller) {
        return ofPerson(projectIds.stream().filter(caller::coversProject), caller);
    }

    // Contains only the flows that the caller can see.
    public Map<Long, AccessLevel> onFlows(Collection<Flow> rows, Caller caller) {
        List<Flow> covered = rows.stream()
                .filter(flow -> caller.coversFlow(flow.getId(), flow.getProjectId()))
                .toList();
        // The person can have a flow through its project, also when the token only covers the flow.
        Map<Long, AccessLevel> levelsOnProjects = ofPerson(covered.stream().map(Flow::getProjectId), caller);
        Map<Long, AccessLevel> levels = new HashMap<>();
        covered.stream()
                .filter(flow -> levelsOnProjects.containsKey(flow.getProjectId()))
                .forEach(flow -> levels.put(flow.getId(), levelsOnProjects.get(flow.getProjectId())));
        List<Long> flowIds = covered.stream().map(Flow::getId).toList();
        for (FlowMember member : flowMembers.findByUserIdAndFlowIdIn(caller.userId(), flowIds)) {
            levels.merge(
                    member.getFlowId(),
                    caller.limit(member.getAccessLevel()),
                    BinaryOperator.maxBy(AccessLevel::compareTo));
        }
        log.debug("User {} can see {} of {} flows", caller.userId(), levels.size(), rows.size());
        return levels;
    }

    // The projects of flows that the caller sees for another reason than the project. They do not see the project then.
    public Set<Long> findProjectsOfSingleFlows(Caller caller) {
        List<Flow> chosen =
                flows.findAllById(caller.selection().map(FlowSelection::flowIds).orElse(Set.of()));
        Set<Long> visibleIds = onFlows(chosen, caller).keySet();
        return Stream.concat(
                        flowMembers.findProjectIds(caller.userId()).stream().filter(caller::coversProject),
                        chosen.stream()
                                .filter(flow -> visibleIds.contains(flow.getId()))
                                .map(Flow::getProjectId))
                .collect(Collectors.toSet());
    }

    // Does not ask whether a token covers the projects.
    private Map<Long, AccessLevel> ofPerson(Stream<Long> projectIds, Caller caller) {
        List<Long> distinct = projectIds.distinct().toList();
        if (caller.admin()) {
            return distinct.stream()
                    .collect(Collectors.toMap(Function.identity(), id -> caller.limit(AccessLevel.MANAGER)));
        }
        return projectMembers.findByUserIdAndProjectIdIn(caller.userId(), distinct).stream()
                .collect(
                        Collectors.toMap(ProjectMember::getProjectId, member -> caller.limit(member.getAccessLevel())));
    }
}
