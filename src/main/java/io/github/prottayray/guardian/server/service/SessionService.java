package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.AppUser;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoSession;
import io.github.prottayray.guardian.server.properties.AuthProperties;
import io.github.prottayray.guardian.server.repository.AppUserRepository;
import io.github.prottayray.guardian.server.repository.SsoLogoutRepository;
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

    private static final String SSO_SUBJECT = "guardian.sso.subject";
    private static final String SSO_SESSION = "guardian.sso.session";
    private static final String SSO_SIGNED_IN_AT = "guardian.sso.signedInAt";

    private final AppUserRepository users;
    private final SsoLogoutRepository logouts;
    private final AuthProperties properties;
    private final Clock clock;

    public void markAuthenticated(HttpSession session) {
        session.setAttribute(AUTHENTICATED_AT, clock.millis());
        log.debug("Recorded a password confirmation in the session");
    }

    // The provider can sign somebody in without asking for anything, so only its own word counts as a confirmation.
    public void startSso(HttpSession session, SsoSession sso) {
        session.setAttribute(SSO_SUBJECT, sso.subject());
        session.setAttribute(SSO_SESSION, sso.sessionId());
        session.setAttribute(SSO_SIGNED_IN_AT, clock.millis());
        if (sso.authenticatedAt() == null) {
            session.removeAttribute(AUTHENTICATED_AT);
        } else {
            // The clock of the provider can be ahead.
            session.setAttribute(
                    AUTHENTICATED_AT,
                    Math.min(clock.millis(), sso.authenticatedAt().toEpochMilli()));
        }
        log.debug("Started a session with single sign-on");
    }

    public void requireRecentAuthentication(HttpSession session) {
        if (!isRecentlyAuthenticated(session)) {
            throw new ApiException(ErrorCode.REAUTHENTICATION_REQUIRED, "Confirm who you are to continue");
        }
    }

    private boolean isRecentlyAuthenticated(HttpSession session) {
        return session != null
                && session.getAttribute(AUTHENTICATED_AT) instanceof Long authenticatedAt
                && clock.millis() - authenticatedAt
                        < properties.reauthenticationWindow().toMillis();
    }

    public boolean isValid(Caller caller, HttpSession session) {
        return session != null
                && !hasReachedAbsoluteTimeout(session)
                && !hasEndedAtProvider(session)
                && users.findById(caller.userId())
                        .filter(AppUser::isActive)
                        .filter(user -> user.getAuthenticationVersion() == caller.authenticationVersion())
                        .isPresent();
    }

    public void end(HttpSession session) {
        if (session != null) {
            session.invalidate();
            log.debug("Ended a session");
        }
    }

    private boolean hasEndedAtProvider(HttpSession session) {
        return session.getAttribute(SSO_SUBJECT) instanceof String subject
                && session.getAttribute(SSO_SIGNED_IN_AT) instanceof Long signedInAt
                && logouts.hasEnded((String) session.getAttribute(SSO_SESSION), subject, signedInAt);
    }

    private boolean hasReachedAbsoluteTimeout(HttpSession session) {
        long age = clock.millis() - session.getCreationTime();
        return age >= properties.sessionAbsoluteTimeout().toMillis();
    }
}
