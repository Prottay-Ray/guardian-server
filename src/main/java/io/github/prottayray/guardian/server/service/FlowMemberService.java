package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowMember;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowMemberRepository;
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
public class FlowMemberService {

    private static final String ACCESS_LEVEL = "accessLevel";

    private final FlowMemberRepository members;
    private final MemberDirectoryService directory;
    private final AccessService access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public MemberListResponse list(long flowId, SessionIdentity caller) {
        requireManager(flowId, caller);
        return directory.toList(members.findByFlowId(flowId));
    }

    @Transactional(readOnly = true)
    public MemberCandidateListResponse findCandidates(long flowId, String text, SessionIdentity caller) {
        requireManager(flowId, caller);
        return directory.findCandidates(text, members.findByFlowId(flowId));
    }

    public void grant(long flowId, long userId, AccessLevel accessLevel, SessionIdentity caller) {
        requireManager(flowId, caller);
        directory.requireAccount(userId);
        FlowMember member = members.findById(new FlowMember.Key(flowId, userId)).orElse(null);
        AccessLevel before = member == null ? null : member.getAccessLevel();
        if (before == accessLevel) {
            return;
        }
        if (member == null) {
            members.save(new FlowMember(flowId, userId, accessLevel));
        } else {
            member.changeAccessLevel(accessLevel);
        }
        audit.record(AuditEntry.of(AuditAction.FLOW_MEMBER_SET, flowId)
                .affecting(userId)
                .changing(ACCESS_LEVEL, before, accessLevel));
        log.info("User {} gave user {} the level {} in flow {}", caller.userId(), userId, accessLevel, flowId);
    }

    public void revoke(long flowId, long userId, SessionIdentity caller) {
        requireManager(flowId, caller);
        FlowMember member = members.findById(new FlowMember.Key(flowId, userId))
                .orElseThrow(() -> new ResourceNotFoundException("Member"));
        members.delete(member);
        audit.record(AuditEntry.of(AuditAction.FLOW_MEMBER_REMOVED, flowId)
                .affecting(userId)
                .changing(ACCESS_LEVEL, member.getAccessLevel(), null));
        log.info("User {} removed user {} from flow {}", caller.userId(), userId, flowId);
    }

    private void requireManager(long flowId, SessionIdentity caller) {
        access.requireFlow(flowId, AccessLevel.MANAGER, caller);
    }
}
