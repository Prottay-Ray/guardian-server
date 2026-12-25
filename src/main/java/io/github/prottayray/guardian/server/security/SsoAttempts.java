package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.SsoAttempt;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

// Keeps in the session what somebody wanted, until they are back from the identity provider.
final class SsoAttempts {

    private static final String RETURN_TO = "guardian.sso.returnTo";
    private static final String CONFIRMATION = "guardian.sso.confirmation";
    private static final String STARTED_AT = "guardian.sso.startedAt";
    private static final String HOME = "/";
    // A path of the console and nothing else, because the browser is sent there.
    private static final Pattern PATH = Pattern.compile("/(?:[\\w\\-.~?=&%+:,][\\w\\-.~?=&%+:,/]{0,2000})?");

    private SsoAttempts() {}

    static void start(HttpServletRequest request, Instant now) {
        String returnTo = request.getParameter("returnTo");
        HttpSession session = request.getSession();
        session.setAttribute(
                RETURN_TO, returnTo != null && PATH.matcher(returnTo).matches() ? returnTo : HOME);
        session.setAttribute(CONFIRMATION, isConfirmation(request));
        session.setAttribute(STARTED_AT, now.toEpochMilli());
    }

    static boolean isConfirmation(HttpServletRequest request) {
        return Boolean.parseBoolean(request.getParameter("confirm"));
    }

    static @Nullable SsoAttempt current(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(STARTED_AT) instanceof Long startedAt
                ? new SsoAttempt(
                        (String) session.getAttribute(RETURN_TO),
                        Boolean.TRUE.equals(session.getAttribute(CONFIRMATION)),
                        Instant.ofEpochMilli(startedAt))
                : null;
    }

    static void end(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(RETURN_TO);
            session.removeAttribute(CONFIRMATION);
            session.removeAttribute(STARTED_AT);
        }
    }
}
