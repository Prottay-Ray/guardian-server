package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowMember;
import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.FlowMemberRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * Looks up the caller's own levels. Access to a project covers its flows, and the higher level counts.
 * A coding agent has at most the levels and projects of its token.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessLevelService {

    private final ProjectMemberRepository projectMembers;
    private final FlowMemberRepository flowMembers;

    // Contains only the projects that the caller can see.
    public Map<Long, AccessLevel> onProjects(Collection<Long> projectIds, Caller caller) {
        List<Long> covered =
                projectIds.stream().distinct().filter(caller::covers).toList();
        if (caller.admin()) {
            return covered.stream()
                    .collect(Collectors.toMap(Function.identity(), id -> caller.limit(AccessLevel.MANAGER)));
        }
        return projectMembers.findByUserIdAndProjectIdIn(caller.userId(), covered).stream()
                .collect(
                        Collectors.toMap(ProjectMember::getProjectId, member -> caller.limit(member.getAccessLevel())));
    }

    // Contains only the flows that the caller can see.
    public Map<Long, AccessLevel> onFlows(Collection<Flow> rows, Caller caller) {
        Map<Long, AccessLevel> levelsOnProjects =
                onProjects(rows.stream().map(Flow::getProjectId).toList(), caller);
        Map<Long, AccessLevel> levels = new HashMap<>();
        rows.stream()
                .filter(flow -> levelsOnProjects.containsKey(flow.getProjectId()))
                .forEach(flow -> levels.put(flow.getId(), levelsOnProjects.get(flow.getProjectId())));
        List<Long> flowIds = rows.stream()
                .filter(flow -> caller.covers(flow.getProjectId()))
                .map(Flow::getId)
                .toList();
        for (FlowMember member : flowMembers.findByUserIdAndFlowIdIn(caller.userId(), flowIds)) {
            levels.merge(
                    member.getFlowId(),
                    caller.limit(member.getAccessLevel()),
                    BinaryOperator.maxBy(AccessLevel::compareTo));
        }
        log.debug("User {} can see {} of {} flows", caller.userId(), levels.size(), rows.size());
        return levels;
    }
}
