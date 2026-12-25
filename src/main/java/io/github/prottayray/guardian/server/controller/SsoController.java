package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiDocumentation;
import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.service.SsoLogoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = ApiDocumentation.SIGN_IN)
@RestController
@RequiredArgsConstructor
public class SsoController {

    private final SsoLogoutService logouts;

    @PostMapping(path = ApiPaths.SSO_LOGOUT, consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @Operation(
            operationId = "endSsoSession",
            summary = "End the sessions of somebody who signed out at the identity provider",
            description = "For the identity provider: OpenID Connect Back-Channel Logout.")
    @SecurityRequirements
    @ApiErrors(ErrorCode.NOT_FOUND)
    void logout(@RequestParam("logout_token") String token) {
        logouts.end(token);
    }
}
