package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.responsedto.ServiceConnectionsResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceInstanceListResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.SdkInstanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Connected instances", description = "Which running services use this server")
@RestController
@RequiredArgsConstructor
public class ServiceInstanceController {

    private final SdkInstanceService sdkInstanceService;

    @GetMapping(ApiPaths.SERVICE_CONNECTIONS)
    @Operation(
            operationId = "getServiceConnections",
            summary = "Say in which environments a service is connected",
            description = "Also says at which address services reach this server.")
    ServiceConnectionsResponse getConnections(@PathVariable long serviceId, Caller caller) {
        return sdkInstanceService.summarize(serviceId, caller);
    }

    @GetMapping(ApiPaths.SERVICE_INSTANCES)
    @AdminOnly
    @Operation(
            operationId = "listServiceInstances",
            summary = "List the instances of a service in an environment",
            description =
                    "The most recent first. Contains those of the last hour, and the latest one when it is older than that.")
    ServiceInstanceListResponse listInstances(@PathVariable long serviceId, @PathVariable long environmentId) {
        return sdkInstanceService.list(new ServiceEnvironment(serviceId, environmentId));
    }
}
