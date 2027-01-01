package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.Membership;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AccessSource;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.mapper.MemberMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.FlowMemberRepository;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import io.github.prottayray.guardian.server.responsedto.AccessListResponse;
import io.github.prottayray.guardian.server.responsedto.GrantedAccessResponse;
import io.github.prottayray.guardian.server.responsedto.PersonAccessResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Inactive accounts are left out, because they cannot sign in.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccessListService {

    private final AccessService access;
    private final AppUserRepository users;
    private final ProjectMemberRepository projectMembers;
    private final FlowMemberRepository flowMembers;

    public AccessListResponse ofProject(long projectId, Caller caller) {
        access.requireProject(projectId, AccessLevel.MANAGER, caller);
        return list(projectMembers.findByProjectId(projectId), List.of());
    }

    public AccessListResponse ofFlow(long flowId, Caller caller) {
        Flow flow = access.requireFlow(flowId, AccessLevel.MANAGER, caller);
        return list(projectMembers.findByProjectId(flow.getProjectId()), flowMembers.findByFlowId(flowId));
    }

    private AccessListResponse list(List<? extends Membership> ofProject, List<? extends Membership> ofFlow) {
        Map<Long, List<GrantedAccessResponse>> grants = new HashMap<>();
        users.findByRole(UserRole.ADMIN)
                .forEach(user -> add(grants, user.getId(), AccessSource.ADMINISTRATOR, AccessLevel.MANAGER));
        ofProject.forEach(row -> add(grants, row.getUserId(), AccessSource.PROJECT, row.getAccessLevel()));
        ofFlow.forEach(row -> add(grants, row.getUserId(), AccessSource.FLOW, row.getAccessLevel()));
        List<PersonAccessResponse> people = users.findAllById(grants.keySet()).stream()
                .filter(user -> user.getStatus() != UserStatus.INACTIVE)
                .sorted(Comparator.comparing(AppUser::getDisplayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(AppUser::getId))
                .map(user -> MemberMapper.toAccess(user, Lookup.require(grants, user.getId())))
                .toList();
        log.debug("Listed {} people with access", people.size());
        return new AccessListResponse(people);
    }

    private static void add(
            Map<Long, List<GrantedAccessResponse>> grants, long userId, AccessSource source, AccessLevel level) {
        grants.computeIfAbsent(userId, id -> new ArrayList<>()).add(new GrantedAccessResponse(source, level));
    }
}
