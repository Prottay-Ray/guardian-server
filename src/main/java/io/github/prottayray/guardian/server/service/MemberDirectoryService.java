package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Membership;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.MemberMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.responsedto.MemberCandidateListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberDirectoryService {

    private final AppUserRepository users;
    private final ActorNameService actorNames;

    public MemberListResponse toList(List<? extends Membership> rows) {
        Map<Long, AppUser> usersById = users
                .findAllById(rows.stream().map(Membership::getUserId).toList())
                .stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        ActorNames names = actorNames.find(rows, row -> Stream.of(row.getModifiedBy()));
        return new MemberListResponse(rows.stream()
                .map(row -> MemberMapper.toResponse(row, Lookup.require(usersById, row.getUserId()), names))
                .sorted(Comparator.comparing(MemberResponse::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(MemberResponse::userId))
                .toList());
    }

    // Administrators are left out, because they already have access to everything.
    public MemberCandidateListResponse findCandidates(String text, List<? extends Membership> members) {
        Map<Long, AccessLevel> levels =
                members.stream().collect(Collectors.toMap(Membership::getUserId, Membership::getAccessLevel));
        List<AppUser> found =
                users.search(text.strip(), UserRole.MEMBER, UserStatus.INACTIVE, Limit.of(Limits.MEMBER_CANDIDATES));
        log.debug("Found {} accounts that can become members", found.size());
        return new MemberCandidateListResponse(found.stream()
                .map(user -> MemberMapper.toCandidate(user, levels.get(user.getId())))
                .toList());
    }

    public void requireAccount(long userId) {
        users.findById(userId)
                .filter(user -> user.getStatus() != UserStatus.INACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("User"));
    }
}
