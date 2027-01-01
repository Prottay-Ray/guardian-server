package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.enums.UserRole;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SsoAttempt;
import io.github.prottayray.guardian.server.model.SsoSession;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

// Starts the same kind of session as a password does. So nothing of the provider stays in it but two IDs.
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
@RequiredArgsConstructor
public class SsoSuccessHandler implements AuthenticationSuccessHandler {

    private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final SessionService sessions;
    private final GuardianProperties guardian;
    private final MeterService meters;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        // SsoUserService gives this to everybody who signs in here.
        SsoUser user = (SsoUser) Objects.requireNonNull(authentication.getPrincipal());
        SsoAttempt attempt = user.getAttempt();
        if (attempt.isConfirmation()) {
            SsoAttempts.end(request);
        } else {
            // Somebody else could have used this browser before, and the session has a limited age.
            request.getSession().invalidate();
        }
        store(user.getCaller(), request, response);
        sessions.startSso(
                request.getSession(),
                new SsoSession(
                        SsoUser.subjectOf(user),
                        user.getIdToken().getClaimAsString("sid"),
                        user.getIdToken().getAuthenticatedAt()));
        meters.countSignIn(SignInResult.SUCCEEDED);
        response.sendRedirect(guardian.consoleUrl() + attempt.returnTo());
    }

    private void store(Caller caller, HttpServletRequest request, HttpServletResponse response) {
        UserDetails details = User.withUsername(caller.toUsername())
                .password("")
                .roles((caller.admin() ? UserRole.ADMIN : UserRole.MEMBER).name())
                .build();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }
}
