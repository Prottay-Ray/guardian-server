package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.enums.SsoProblem;
import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.exception.SsoException;
import io.github.prottayray.guardian.server.model.SsoAttempt;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.service.MeterService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

// A browser is here, not a program. So the console gets it back, with the reason in the address.
@Slf4j
@Component
@ConditionalOnBooleanProperty("guardian.sso.enabled")
@RequiredArgsConstructor
public class SsoFailureHandler implements AuthenticationFailureHandler {

    // What a provider answers when the person cancels or is not allowed to use Guardian.
    private static final Set<String> REFUSALS = Set.of("access_denied", "login_required", "interaction_required");

    private final GuardianProperties guardian;
    private final MeterService meters;

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException, ServletException {
        // Not the fault of the provider. OutageFilter answers, as for everything else.
        if (DataFailures.isOutage(exception)) {
            throw new ServletException("Nobody can sign in", exception);
        }
        SsoProblem problem = problemOf(exception);
        if (problem == SsoProblem.PROVIDER_FAILED) {
            log.error("Single sign-on failed", exception);
        } else {
            log.warn("Single sign-on ended with {}", problem);
            meters.countSignIn(problem == SsoProblem.RATE_LIMITED ? SignInResult.REJECTED : SignInResult.FAILED);
        }
        SsoAttempt attempt = SsoAttempts.current(request);
        SsoAttempts.end(request);
        response.sendRedirect(address(problem, attempt));
    }

    private String address(SsoProblem problem, @Nullable SsoAttempt attempt) {
        return UriComponentsBuilder.fromUriString(guardian.consoleUrl() + "/sign-in")
                .queryParam("error", problem)
                .queryParam("to", "{to}")
                .encode()
                .buildAndExpand(attempt == null ? "/" : attempt.returnTo())
                .toUriString();
    }

    private static SsoProblem problemOf(AuthenticationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SsoException known) {
                return known.getProblem();
            }
        }
        return exception instanceof OAuth2AuthenticationException refused
                        && REFUSALS.contains(refused.getError().getErrorCode())
                ? SsoProblem.PROVIDER_REFUSED
                : SsoProblem.PROVIDER_FAILED;
    }
}
