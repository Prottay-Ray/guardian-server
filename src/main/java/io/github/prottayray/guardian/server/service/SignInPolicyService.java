package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.properties.SsoProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Who can use a password while single sign-on is on.
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInPolicyService {

    // Somebody who left cannot sign in any more. So this is how long their coding agents go on at most.
    private static final Duration AGENTS_GO_ON = Duration.ofDays(7);

    private final SsoProperties sso;
    private final AppUserRepository users;
    private final Clock clock;

    public boolean canUsePassword(AppUser user) {
        return user.hasPassword() && (!sso.enabled() || user.isEmergency() || isOnlyWayIn(user));
    }

    // Until there is an emergency account, administrators keep their passwords. Otherwise turning on single sign-on
    // with a mistake would lock out everyone.
    public boolean isOnlyWayIn(AppUser user) {
        return user.isAdmin() && user.hasPassword() && !users.existsUsableInEmergency();
    }

    public boolean canSetPassword(AppUser user) {
        return !sso.enabled() || user.isEmergency();
    }

    public void requirePasswordUse(AppUser user) {
        require(canUsePassword(user), user);
    }

    public void requirePasswordChange(AppUser user) {
        require(canSetPassword(user), user);
    }

    private static void require(boolean isAllowed, AppUser user) {
        if (!isAllowed) {
            log.debug("User {} has no password while single sign-on is on", user.getId());
            throw new ApiException(
                    ErrorCode.SSO_ENABLED,
                    "This account signs in with single sign-on. Only an emergency account has a password");
        }
    }

    public boolean mustSignInAgain(AppUser owner) {
        Instant lastSignIn = owner.getLastLoginAt();
        return sso.enabled()
                && (lastSignIn == null || lastSignIn.plus(AGENTS_GO_ON).isBefore(clock.instant()));
    }
}
