package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.responsedto.UserResponse;

public final class UserMapper {

    private UserMapper() {}

    public static UserResponse toResponse(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                user.getStatus(),
                user.isLinked(),
                user.isEmergency(),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getModifiedAt());
    }
}
