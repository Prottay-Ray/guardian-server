package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.ReauthenticateRequest;
import io.github.prottayray.guardian.server.responsedto.AuthOptionsResponse;
import io.github.prottayray.guardian.server.responsedto.UserResponse;
import io.github.prottayray.guardian.server.security.RateLimited;
import io.github.prottayray.guardian.server.service.ForgotPasswordService;
import io.github.prottayray.guardian.server.service.PasswordService;
import io.github.prottayray.guardian.server.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = ApiDocumentation.SIGN_IN, description = "Sessions and passwords")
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
    @Operation(
            operationId = "getCsrfToken",
            summary = "Get a CSRF token",
            description = "The token is in the cookie `XSRF-TOKEN`.")
    @SecurityRequirements
    void csrf(CsrfToken token) {
        token.getToken();
    }

    @GetMapping("/options")
    @Operation(operationId = "getSignInOptions", summary = "See which ways to sign in and recover a password there are")
    @SecurityRequirements
    AuthOptionsResponse options() {
        return forgotPasswordService.options();
    }

    @GetMapping("/me")
    @Operation(operationId = "getCurrentUser", summary = "Get the account of the caller")
    UserResponse me(Caller caller) {
        return userService.get(caller.userId());
    }

    @PostMapping("/reauthenticate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.REAUTHENTICATE, scope = RateLimitScope.ACCOUNT)
    @Operation(
            operationId = "confirmPassword",
            summary = "Confirm the password again",
            description = "Needed before sensitive changes, which otherwise answer with `REAUTHENTICATION_REQUIRED`. "
                    + "Somebody with single sign-on goes to `/auth/sso?confirm=true` instead.")
    @ApiErrors({ErrorCode.INVALID_CREDENTIALS, ErrorCode.SSO_ENABLED})
    void reauthenticate(Caller caller, HttpSession session, @Valid @RequestBody ReauthenticateRequest request) {
        passwordService.reauthenticate(caller.userId(), request, session);
    }
}
