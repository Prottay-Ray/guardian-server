package io.github.prottayray.guardian.server.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;

public final class LoginRequests {

    public static final String EMAIL_PARAMETER = "email";

    private LoginRequests() {}

    public static String account(HttpServletRequest request) {
        String email = request.getParameter(EMAIL_PARAMETER);
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
