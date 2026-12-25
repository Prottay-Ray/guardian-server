package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.IssueCredentialRequest;
import io.github.prottayray.guardian.server.responsedto.CredentialResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.IssuedCredentialResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.CredentialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
        name = "Credentials",
        description = "Secrets with which a service signs its requests. There is one active credential per environment")
@RestController
@RequestMapping(ApiPaths.CREDENTIALS)
@AdminOnly
@RequiredArgsConstructor
public class CredentialController {

    private final CredentialService credentialService;

    @GetMapping
    @Operation(operationId = "listCredentials", summary = "List the credentials of a service")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<CredentialResponse> list(
            @PathVariable long serviceId,
            @RequestParam(required = false) Long environmentId,
            @ParameterObject @Valid CursorPageRequest page) {
        return credentialService.list(serviceId, environmentId, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresRecentAuthentication
    @Operation(
            operationId = "createCredential",
            summary = "Create the first credential for an environment",
            description = "The secret is only returned here.")
    IssuedCredentialResponse generate(
            @PathVariable long serviceId, @Valid @RequestBody IssueCredentialRequest request) {
        return credentialService.generate(serviceId, request.environmentId());
    }

    @PostMapping("/rotate")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresRecentAuthentication
    @Operation(
            operationId = "rotateCredential",
            summary = "Replace the active credential of an environment",
            description = "The earlier credential keeps working for a short time. The secret is only returned here.")
    IssuedCredentialResponse rotate(
            @PathVariable long serviceId,
            @Valid @RequestBody IssueCredentialRequest request,
            SessionIdentity identity) {
        return credentialService.rotate(serviceId, request.environmentId(), identity.userId());
    }

    @PostMapping("/{credentialId}/revoke")
    @RequiresRecentAuthentication
    @Operation(operationId = "revokeCredential", summary = "End a credential at once")
    CredentialResponse revoke(@PathVariable long serviceId, @PathVariable long credentialId, SessionIdentity identity) {
        return credentialService.revoke(serviceId, credentialId, identity.userId());
    }
}
