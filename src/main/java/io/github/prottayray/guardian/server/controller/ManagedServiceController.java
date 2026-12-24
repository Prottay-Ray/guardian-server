package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CreateServiceRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateServiceRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.ManagedServiceResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.ManagedServiceService;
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

@RestController
@RequestMapping(ApiPaths.SERVICES)
@RequiredArgsConstructor
public class ManagedServiceController {

    private final ManagedServiceService managedServiceService;

    @GetMapping
    CursorPageResponse<ManagedServiceResponse> list(
            @RequestParam(required = false) Long projectId,
            @ParameterObject @Valid CursorPageRequest page,
            SessionIdentity identity) {
        return managedServiceService.list(projectId, page, identity);
    }

    @GetMapping("/{id}")
    ManagedServiceResponse get(@PathVariable long id) {
        return managedServiceService.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @AdminOnly
    ManagedServiceResponse create(@Valid @RequestBody CreateServiceRequest request) {
        return managedServiceService.create(request);
    }

    @PatchMapping("/{id}")
    @AdminOnly
    ManagedServiceResponse update(@PathVariable long id, @Valid @RequestBody UpdateServiceRequest request) {
        return managedServiceService.update(id, request);
    }
}
