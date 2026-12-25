package io.github.prottayray.guardian.server.security;

import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.enums.SignInResult;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.service.MeterService;
import io.github.prottayray.guardian.server.service.RateLimitService;
import io.github.prottayray.guardian.server.service.SessionService;
import io.github.prottayray.guardian.server.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final UserService userService;
    private final RateLimitService rateLimitService;
    private final SessionService sessionService;
    private final MeterService meters;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        SessionIdentity identity = SessionIdentity.from(authentication).orElseThrow();
        userService.recordLogin(identity.userId());
        rateLimitService.reset(RateLimitedAction.LOGIN, RateLimitScope.ACCOUNT, LoginRequests.account(request));
        sessionService.markAuthenticated(request.getSession());
        meters.countSignIn(SignInResult.SUCCEEDED);
        response.setStatus(HttpStatus.NO_CONTENT.value());
    }
}
