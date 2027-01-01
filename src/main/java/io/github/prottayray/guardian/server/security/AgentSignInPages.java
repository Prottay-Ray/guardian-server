package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/*
 * A person sees the answer, so both lead to the console. An error never goes back to the program by itself. Otherwise
 * an address of Guardian could send people anywhere.
 */
@Slf4j
@RequiredArgsConstructor
public class AgentSignInPages implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private static final String PAGE = "/connect-agent";

    private final GuardianProperties guardian;

    // What Spring Security takes for a code is only the ID of the request here. The code comes when the person agrees.
    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        OAuth2AuthorizationCode code =
                ((OAuth2AuthorizationCodeRequestAuthenticationToken) authentication).getAuthorizationCode();
        // Without a code, this would not have been a success.
        String id = Objects.requireNonNull(code).getTokenValue();
        response.sendRedirect(guardian.consoleUrl() + PAGE + "?request=" + id);
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        AgentSignInProblem problem = exception instanceof AgentSignInException known
                ? known.getProblem()
                : AgentSignInProblem.REQUEST_INVALID;
        log.warn("A coding agent cannot ask to connect: {}, {}", problem, exception.getMessage());
        response.sendRedirect(guardian.consoleUrl() + PAGE + "?error=" + problem);
    }
}
