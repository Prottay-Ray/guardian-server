package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.enums.UserStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.UserAccess;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.requestdto.UpdateUserRequest;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Which role, status and mark an account can get.
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAccessService {

    private final SsoProperties sso;

    public void requireCreatable(UserRole role, boolean isForEmergency) {
        requireAdmin(role, isForEmergency);
        if (role == UserRole.ADMIN && !isForEmergency) {
            requireOwnRoles();
        }
    }

    public UserAccess resolve(AppUser user, UpdateUserRequest request) {
        if (request.status() == UserStatus.INVITED) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Status can only be set to ACTIVE or INACTIVE");
        }
        return new UserAccess(
                Objects.requireNonNullElse(request.role(), user.getRole()),
                resolveStatus(user, request.status()),
                Objects.requireNonNullElse(request.emergency(), user.isEmergency()));
    }

    // Reactivating someone who has no way to sign in returns them to INVITED.
    private static UserStatus resolveStatus(AppUser user, @Nullable UserStatus requested) {
        if (requested == null) {
            return user.getStatus();
        }
        boolean canSignIn = user.hasPassword() || user.isLinked();
        return requested == UserStatus.ACTIVE && !canSignIn ? UserStatus.INVITED : requested;
    }

    // The caller has locked the active administrators.
    public void requireAllowed(AppUser user, UserAccess wanted, List<AppUser> activeAdmins) {
        requireAdmin(wanted.role(), wanted.emergency());
        requirePasswordForEmergency(user, wanted);
        if (wanted.role() != user.getRole() && !user.isEmergency()) {
            requireOwnRoles();
        }
        boolean staysActiveAdmin = wanted.role() == UserRole.ADMIN && wanted.status() == UserStatus.ACTIVE;
        if (!staysActiveAdmin && activeAdmins.equals(List.of(user))) {
            throw new ApiException(
                    ErrorCode.LAST_ADMIN, "The last active administrator cannot be demoted or deactivated");
        }
        if (user.isUsableInEmergency() && !(staysActiveAdmin && wanted.emergency())) {
            requireAnotherEmergencyAccount(user, activeAdmins);
        }
    }

    private static void requirePasswordForEmergency(AppUser user, UserAccess wanted) {
        if (wanted.emergency() && user.isLinked()) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    "This account signs in with single sign-on. Add a separate account for emergencies");
        }
    }

    private void requireAnotherEmergencyAccount(AppUser user, List<AppUser> activeAdmins) {
        boolean hasAnother =
                activeAdmins.stream().anyMatch(admin -> !admin.equals(user) && admin.isUsableInEmergency());
        if (sso.enabled() && !hasAnother) {
            log.warn("User {} stays an emergency account, because there is no other", user.getId());
            throw new ApiException(
                    ErrorCode.LAST_EMERGENCY_ACCOUNT,
                    "Nobody could sign in when the identity provider is down. Add another emergency account first");
        }
    }

    private static void requireAdmin(UserRole role, boolean isForEmergency) {
        if (isForEmergency && role != UserRole.ADMIN) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "Only an administrator can be an emergency account");
        }
    }

    private void requireOwnRoles() {
        if (sso.managesRoles()) {
            throw new ApiException(
                    ErrorCode.ROLES_MANAGED,
                    "A group of the identity provider decides who is an administrator, so change it there");
        }
    }
}
