package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.ReplaceNetworksRequest;
import io.github.prottayray.guardian.server.responsedto.AllowedNetworkListResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.security.RequiresRecentAuthentication;
import io.github.prottayray.guardian.server.service.AllowedNetworkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Allowed networks", description = "From where a service may use its credentials in an environment")
@RestController
@RequestMapping(ApiPaths.ALLOWED_NETWORKS)
@AdminOnly
@RequiredArgsConstructor
public class AllowedNetworkController {

    private final AllowedNetworkService allowedNetworkService;

    @GetMapping
    @Operation(operationId = "listAllowedNetworks", summary = "List the networks a service may connect from")
    AllowedNetworkListResponse list(@PathVariable long serviceId, @PathVariable long environmentId) {
        return allowedNetworkService.list(new ServiceEnvironment(serviceId, environmentId));
    }

    @PutMapping
    @RequiresRecentAuthentication
    @Operation(
            operationId = "replaceAllowedNetworks",
            summary = "Change the networks a service may connect from",
            description = "Applies at once and to all credentials of the environment, also after a rotation.")
    @ApiErrors(ErrorCode.STALE_EDIT)
    AllowedNetworkListResponse replace(
            @PathVariable long serviceId,
            @PathVariable long environmentId,
            @Valid @RequestBody ReplaceNetworksRequest request,
            SessionIdentity identity) {
        return allowedNetworkService.replace(
                new ServiceEnvironment(serviceId, environmentId), request, identity.userId());
    }
}
