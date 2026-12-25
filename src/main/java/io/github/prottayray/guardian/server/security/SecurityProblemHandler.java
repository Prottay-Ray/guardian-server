package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.SignInAuditService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

// Answers security failures with problem documents instead of Spring Security's redirects and error pages.
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityProblemHandler
        implements AuthenticationFailureHandler, AuthenticationEntryPoint, AccessDeniedHandler {

    private final ProblemResponseWriter problemWriter;
    private final SignInAuditService signInAudit;
    private final MeterService meters;

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException, ServletException {
        // The server failed and not the person, so the password may be right.
        if (exception instanceof AuthenticationServiceException) {
            throw new ServletException("Nobody can sign in", exception);
        }
        log.warn("Login failed: {}", exception.getClass().getSimpleName());
        meters.countSignIn(SignInResult.FAILED);
        signInAudit.recordFailure(LoginRequests.account(request));
        problemWriter.write(response, ErrorCode.INVALID_CREDENTIALS, "The email or password is incorrect");
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        log.debug("Rejected unauthenticated request");
        problemWriter.write(response, ErrorCode.UNAUTHENTICATED, "Sign in to continue");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException {
        log.warn("Access denied: {}", exception.getClass().getSimpleName());
        problemWriter.write(response, ErrorCode.ACCESS_DENIED, "Access is denied");
    }
}
