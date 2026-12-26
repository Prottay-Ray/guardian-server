package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CreateEnvironmentRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateEnvironmentRequest;
import io.github.prottayray.guardian.server.responsedto.AudienceListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.EnvironmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Environments", description = "Development, Production and any number of staging environments")
@RestController
@RequestMapping(ApiPaths.ENVIRONMENTS)
@RequiredArgsConstructor
public class EnvironmentController {

    private final EnvironmentService environmentService;

    @GetMapping
    @Operation(operationId = "listEnvironments", summary = "List all environments")
    EnvironmentListResponse list() {
        return environmentService.list();
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getEnvironment", summary = "Get an environment")
    EnvironmentResponse get(@PathVariable long id) {
        return environmentService.get(id);
    }

    @GetMapping("/{id}/audiences")
    @Operation(operationId = "listAudiences", summary = "Suggest audience IDs that were already used in an environment")
    AudienceListResponse listAudiences(@PathVariable long id, Caller caller) {
        return environmentService.listAudiences(id, caller);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @AdminOnly
    @Operation(operationId = "createEnvironment", summary = "Add a staging environment")
    EnvironmentResponse create(@Valid @RequestBody CreateEnvironmentRequest request) {
        return environmentService.create(request);
    }

    @PatchMapping("/{id}")
    @AdminOnly
    @Operation(
            operationId = "updateEnvironment",
            summary = "Change an environment",
            description =
                    "Only the description of Development and Production can change. An environment with settings for "
                            + "audiences cannot become protected.")
    @ApiErrors({ErrorCode.ENVIRONMENT_FIXED, ErrorCode.ENVIRONMENT_IN_USE})
    EnvironmentResponse update(@PathVariable long id, @Valid @RequestBody UpdateEnvironmentRequest request) {
        return environmentService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @AdminOnly
    @Operation(operationId = "deleteEnvironment", summary = "Delete a staging environment that was never used")
    @ApiErrors({ErrorCode.ENVIRONMENT_FIXED, ErrorCode.ENVIRONMENT_IN_USE})
    void delete(@PathVariable long id) {
        environmentService.delete(id);
    }
}
