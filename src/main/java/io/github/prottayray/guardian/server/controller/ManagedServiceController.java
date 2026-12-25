package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CreateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateServiceRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.ManagedServiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Services", description = "Backend services that use the SDK")
@RestController
@RequestMapping(ApiPaths.SERVICES)
@RequiredArgsConstructor
public class ManagedServiceController {

    private final ManagedServiceService managedServiceService;

    @GetMapping
    @Operation(
            operationId = "listServices",
            summary = "List services",
            description = "With `projectId`, only the ones that flows of this project may use.")
    @ApiErrors({ErrorCode.INVALID_CURSOR, ErrorCode.NOT_FOUND})
    CursorPageResponse<ManagedServiceResponse> list(
            @RequestParam(required = false) Long projectId,
            @ParameterObject @Valid CursorPageRequest page,
            SessionIdentity identity) {
        return managedServiceService.list(projectId, page, identity);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getService", summary = "Get a service")
    ManagedServiceResponse get(@PathVariable long id) {
        return managedServiceService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @AdminOnly
    @Operation(operationId = "createService", summary = "Add a service")
    ManagedServiceResponse create(@Valid @RequestBody CreateServiceRequest request) {
        return managedServiceService.create(request);
    }

    @PatchMapping("/{id}")
    @AdminOnly
    @Operation(
            operationId = "updateService",
            summary = "Change a service",
            description = "A service cannot be deactivated while a flow that uses it is on.")
    @ApiErrors(ErrorCode.SERVICE_IN_USE)
    ManagedServiceResponse update(@PathVariable long id, @Valid @RequestBody UpdateServiceRequest request) {
        return managedServiceService.update(id, request);
    }
}
