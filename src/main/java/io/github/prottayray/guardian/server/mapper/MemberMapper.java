package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.entity.Membership;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.MemberCandidateResponse;
import io.github.prottayray.guardian.server.responsedto.MemberResponse;
import org.jspecify.annotations.Nullable;

public final class MemberMapper {

    private MemberMapper() {}

    public static MemberResponse toResponse(Membership membership, AppUser user, ActorNames names) {
        return new MemberResponse(
                user.getId(),
                user.getDisplayName(),
                user.getEmail(),
                user.getStatus(),
                membership.getAccessLevel(),
                membership.getModifiedBy(),
                names.of(membership.getModifiedBy()),
                membership.getModifiedAt());
    }

    public static MemberCandidateResponse toCandidate(AppUser user, @Nullable AccessLevel accessLevel) {
        return new MemberCandidateResponse(user.getId(), user.getDisplayName(), user.getEmail(), accessLevel);
    }
}
