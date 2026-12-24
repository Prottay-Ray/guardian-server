package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.ReauthenticateRequest;
import io.github.prottayray.guardian.server.responsedto.AuthOptionsResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import io.github.prottayray.guardian.server.security.RateLimited;
import io.github.prottayray.guardian.server.service.ForgotPasswordService;
import io.github.prottayray.guardian.server.service.PasswordService;
import io.github.prottayray.guardian.server.service.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.AUTH)
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final PasswordService passwordService;
    private final ForgotPasswordService forgotPasswordService;

    // Reading the token makes Spring Security write the XSRF-TOKEN cookie.
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf(CsrfToken token) {
        token.getToken();
    }

    @GetMapping("/options")
    AuthOptionsResponse options() {
        return forgotPasswordService.options();
    }

    @GetMapping("/me")
    UserResponse me(SessionIdentity identity) {
        return userService.get(identity.userId());
    }

    @PostMapping("/reauthenticate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.REAUTHENTICATE, scope = RateLimitScope.ACCOUNT)
    void reauthenticate(
            SessionIdentity identity, HttpSession session, @Valid @RequestBody ReauthenticateRequest request) {
        passwordService.reauthenticate(identity.userId(), request, session);
    }
}
