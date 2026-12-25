package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;

public record UserAccess(UserRole role, UserStatus status, boolean emergency) {}
