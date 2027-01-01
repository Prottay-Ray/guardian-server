package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.service.SignInAuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

// Runs after the session has ended, so that nothing can keep someone signed in.
@Component
@RequiredArgsConstructor
public class SignOutHandler implements LogoutSuccessHandler {

    private final SignInAuditService signInAudit;

    @Override
    public void onLogoutSuccess(
            HttpServletRequest request, HttpServletResponse response, @Nullable Authentication authentication) {
        Caller.from(authentication).ifPresent(signInAudit::recordSignOut);
        response.setStatus(HttpStatus.NO_CONTENT.value());
    }
}
