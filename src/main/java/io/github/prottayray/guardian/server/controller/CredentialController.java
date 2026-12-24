package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.IssueCredentialRequest;
import io.github.prottayray.guardian.server.responsedto.CredentialResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.IssuedCredentialResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.CredentialService;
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

@RestController
@RequestMapping(ApiPaths.CREDENTIALS)
@AdminOnly
@RequiredArgsConstructor
public class CredentialController {

    private final CredentialService credentialService;

    @GetMapping
    CursorPageResponse<CredentialResponse> list(
            @PathVariable long serviceId,
            @RequestParam(required = false) Long environmentId,
            @ParameterObject @Valid CursorPageRequest page) {
        return credentialService.list(serviceId, environmentId, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresRecentAuthentication
    IssuedCredentialResponse generate(
            @PathVariable long serviceId, @Valid @RequestBody IssueCredentialRequest request) {
        return credentialService.generate(serviceId, request.environmentId());
    }

    @PostMapping("/rotate")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresRecentAuthentication
    IssuedCredentialResponse rotate(
            @PathVariable long serviceId,
            @Valid @RequestBody IssueCredentialRequest request,
            SessionIdentity identity) {
        return credentialService.rotate(serviceId, request.environmentId(), identity.userId());
    }

    @PostMapping("/{credentialId}/revoke")
    @RequiresRecentAuthentication
    CredentialResponse revoke(@PathVariable long serviceId, @PathVariable long credentialId, SessionIdentity identity) {
        return credentialService.revoke(serviceId, credentialId, identity.userId());
    }
}
