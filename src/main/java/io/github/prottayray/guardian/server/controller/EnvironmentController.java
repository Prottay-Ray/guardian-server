package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CreateEnvironmentRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateEnvironmentRequest;
import io.github.prottayray.guardian.server.responsedto.AudienceListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentListResponse;
import io.github.prottayray.guardian.server.responsedto.EnvironmentResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.EnvironmentService;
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

@RestController
@RequestMapping(ApiPaths.ENVIRONMENTS)
@RequiredArgsConstructor
public class EnvironmentController {

    private final EnvironmentService environmentService;

    @GetMapping
    EnvironmentListResponse list() {
        return environmentService.list();
    }

    @GetMapping("/{id}")
    EnvironmentResponse get(@PathVariable long id) {
        return environmentService.get(id);
    }

    @GetMapping("/{id}/audiences")
    AudienceListResponse listAudiences(@PathVariable long id, SessionIdentity identity) {
        return environmentService.listAudiences(id, identity);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @AdminOnly
    EnvironmentResponse create(@Valid @RequestBody CreateEnvironmentRequest request) {
        return environmentService.create(request);
    }

    @PatchMapping("/{id}")
    @AdminOnly
    EnvironmentResponse update(@PathVariable long id, @Valid @RequestBody UpdateEnvironmentRequest request) {
        return environmentService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @AdminOnly
    void delete(@PathVariable long id) {
        environmentService.delete(id);
    }
}
