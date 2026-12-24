package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ProjectMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.ProjectMemberRepository;
import io.github.prottayray.guardian.server.responsedto.MemberCandidateListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberListResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProjectMemberService {

    private final ProjectMemberRepository members;
    private final MemberDirectoryService directory;
    private final AccessService access;

    @Transactional(readOnly = true)
    public MemberListResponse list(long projectId, SessionIdentity caller) {
        requireManager(projectId, caller);
        return directory.toList(members.findByProjectId(projectId));
    }

    @Transactional(readOnly = true)
    public MemberCandidateListResponse findCandidates(long projectId, String text, SessionIdentity caller) {
        requireManager(projectId, caller);
        return directory.findCandidates(text, members.findByProjectId(projectId));
    }

    public void grant(long projectId, long userId, AccessLevel accessLevel, SessionIdentity caller) {
        requireManager(projectId, caller);
        directory.requireAccount(userId);
        members.findById(new ProjectMember.Key(projectId, userId))
                .ifPresentOrElse(
                        member -> member.changeAccessLevel(accessLevel),
                        () -> members.save(new ProjectMember(projectId, userId, accessLevel)));
        log.info("User {} gave user {} the level {} in project {}", caller.userId(), userId, accessLevel, projectId);
    }

    public void revoke(long projectId, long userId, SessionIdentity caller) {
        requireManager(projectId, caller);
        ProjectMember member = members.findById(new ProjectMember.Key(projectId, userId))
                .orElseThrow(() -> new ResourceNotFoundException("Member"));
        members.delete(member);
        log.info("User {} removed user {} from project {}", caller.userId(), userId, projectId);
    }

    private void requireManager(long projectId, SessionIdentity caller) {
        access.requireProject(projectId, AccessLevel.MANAGER, caller);
    }
}
