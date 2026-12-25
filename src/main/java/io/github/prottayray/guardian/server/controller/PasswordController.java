package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.ChangePasswordRequest;
import io.github.prottayray.guardian.server.requestdto.ForgotPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.SetPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.TokenCheckRequest;
import io.github.prottayray.guardian.server.responsedto.TokenCheckResponse;
import io.github.prottayray.guardian.server.security.RateLimited;
import io.github.prottayray.guardian.server.service.ForgotPasswordService;
import io.github.prottayray.guardian.server.service.PasswordRedemptionService;
import io.github.prottayray.guardian.server.service.PasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = ApiDocumentation.SIGN_IN)
@RestController
@RequiredArgsConstructor
public class PasswordController {

    private final PasswordService passwordService;
    private final PasswordRedemptionService passwordRedemptionService;
    private final ForgotPasswordService forgotPasswordService;

    @PostMapping(ApiPaths.AUTH + "/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.CHANGE_PASSWORD, scope = RateLimitScope.ACCOUNT)
    @Operation(
            operationId = "changePassword",
            summary = "Change the own password",
            description = "Ends all other sessions of the account.")
    @ApiErrors(ErrorCode.INVALID_CREDENTIALS)
    void change(SessionIdentity identity, HttpSession session, @Valid @RequestBody ChangePasswordRequest request) {
        passwordService.change(identity.userId(), request, session);
    }

    @PostMapping(ApiPaths.FORGOT_PASSWORD)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RateLimited(action = RateLimitedAction.FORGOT_PASSWORD, scope = RateLimitScope.IP)
    @Operation(
            operationId = "requestPasswordLink",
            summary = "Ask for a link to set a new password",
            description = "Answers the same whether or not the account exists.")
    @SecurityRequirements
    @ApiErrors(ErrorCode.EMAIL_DISABLED)
    void forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        forgotPasswordService.request(request);
    }

    @PostMapping(ApiPaths.SET_PASSWORD)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.SET_PASSWORD, scope = RateLimitScope.IP)
    @Operation(operationId = "setPassword", summary = "Set a password with a link")
    @SecurityRequirements
    @ApiErrors({ErrorCode.INVALID_PASSWORD_TOKEN, ErrorCode.INVALID_PASSWORD_CODE})
    void set(@Valid @RequestBody SetPasswordRequest request) {
        passwordRedemptionService.redeem(request);
    }

    @PostMapping(ApiPaths.SET_PASSWORD_CHECK)
    @RateLimited(action = RateLimitedAction.SET_PASSWORD, scope = RateLimitScope.IP)
    @Operation(operationId = "checkPasswordLink", summary = "Check whether a link to set a password still works")
    @SecurityRequirements
    TokenCheckResponse checkToken(@Valid @RequestBody TokenCheckRequest request) {
        return passwordRedemptionService.check(request);
    }
}
