package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.ChangePasswordRequest;
import io.github.prottayray.guardian.server.requestdto.ForgotPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.SetPasswordRequest;
import io.github.prottayray.guardian.server.requestdto.TokenCheckRequest;
import io.github.prottayray.guardian.server.responsedto.PasswordLinkResponse;
import io.github.prottayray.guardian.server.responsedto.TokenCheckResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RateLimited;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.ForgotPasswordService;
import io.github.prottayray.guardian.server.service.PasswordLinkDeliveryService;
import io.github.prottayray.guardian.server.service.PasswordLinkService;
import io.github.prottayray.guardian.server.service.PasswordService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PasswordController {

    private final PasswordService passwordService;
    private final PasswordLinkService passwordLinkService;
    private final PasswordLinkDeliveryService deliveryService;
    private final ForgotPasswordService forgotPasswordService;

    @PostMapping(ApiPaths.AUTH + "/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.CHANGE_PASSWORD, scope = RateLimitScope.ACCOUNT)
    void change(SessionIdentity identity, HttpSession session, @Valid @RequestBody ChangePasswordRequest request) {
        passwordService.change(identity.userId(), request, session);
    }

    @PostMapping(ApiPaths.FORGOT_PASSWORD)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RateLimited(action = RateLimitedAction.FORGOT_PASSWORD, scope = RateLimitScope.IP)
    void forgot(@Valid @RequestBody ForgotPasswordRequest request) {
        forgotPasswordService.request(request);
    }

    @PostMapping(ApiPaths.SET_PASSWORD)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RateLimited(action = RateLimitedAction.SET_PASSWORD, scope = RateLimitScope.IP)
    void set(@Valid @RequestBody SetPasswordRequest request) {
        passwordLinkService.redeem(request);
    }

    @PostMapping(ApiPaths.SET_PASSWORD_CHECK)
    @RateLimited(action = RateLimitedAction.SET_PASSWORD, scope = RateLimitScope.IP)
    TokenCheckResponse checkToken(@Valid @RequestBody TokenCheckRequest request) {
        return passwordLinkService.check(request);
    }

    @PostMapping(ApiPaths.USERS + "/{id}/password-link")
    @AdminOnly
    @RequiresRecentAuthentication
    PasswordLinkResponse issueLink(@PathVariable long id) {
        return deliveryService.sendLink(id);
    }
}
