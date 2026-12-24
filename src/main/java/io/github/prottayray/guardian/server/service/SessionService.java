package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private static final String AUTHENTICATED_AT = "guardian.authenticatedAt";

    private final AppUserRepository users;
    private final AuthProperties properties;
    private final Clock clock;

    public void markAuthenticated(HttpSession session) {
        session.setAttribute(AUTHENTICATED_AT, clock.millis());
        log.debug("Recorded a password confirmation in the session");
    }

    public void requireRecentAuthentication(HttpSession session) {
        if (!isRecentlyAuthenticated(session)) {
            throw new ApiException(ErrorCode.REAUTHENTICATION_REQUIRED, "Confirm your password to continue");
        }
    }

    private boolean isRecentlyAuthenticated(HttpSession session) {
        return session != null
                && session.getAttribute(AUTHENTICATED_AT) instanceof Long authenticatedAt
                && clock.millis() - authenticatedAt
                        < properties.reauthenticationWindow().toMillis();
    }

    public boolean isValid(SessionIdentity identity, HttpSession session) {
        return session != null
                && !hasReachedAbsoluteTimeout(session)
                && users.findById(identity.userId())
                        .filter(AppUser::isActive)
                        .filter(user -> user.getAuthenticationVersion() == identity.authenticationVersion())
                        .isPresent();
    }

    public void end(HttpSession session) {
        if (session != null) {
            session.invalidate();
            log.debug("Ended a session");
        }
    }

    private boolean hasReachedAbsoluteTimeout(HttpSession session) {
        long age = clock.millis() - session.getCreationTime();
        return age >= properties.sessionAbsoluteTimeout().toMillis();
    }
}
