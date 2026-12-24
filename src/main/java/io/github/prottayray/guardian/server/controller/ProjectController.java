package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CreateProjectRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateProjectRequest;
import io.github.prottayray.guardian.server.responsedto.ProjectListResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceListResponse;
import io.github.prottayray.guardian.server.service.ProjectAssignmentService;
import io.github.prottayray.guardian.server.service.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.PROJECTS)
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectAssignmentService projectAssignmentService;

    @GetMapping
    ProjectListResponse list(SessionIdentity identity) {
        return projectService.list(identity);
    }

    @GetMapping("/{projectId}")
    ProjectResponse get(@PathVariable long projectId, SessionIdentity identity) {
        return projectService.get(projectId, identity);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProjectResponse create(@Valid @RequestBody CreateProjectRequest request, SessionIdentity identity) {
        return projectService.create(request, identity);
    }

    @PatchMapping("/{projectId}")
    ProjectResponse update(
            @PathVariable long projectId, @Valid @RequestBody UpdateProjectRequest request, SessionIdentity identity) {
        return projectService.update(projectId, request, identity);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long projectId, SessionIdentity identity) {
        projectService.delete(projectId, identity);
    }

    @GetMapping("/{projectId}/services")
    ProjectServiceListResponse listServices(@PathVariable long projectId, SessionIdentity identity) {
        return projectAssignmentService.list(projectId, identity);
    }

    @PutMapping("/{projectId}/services/{serviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assignService(@PathVariable long projectId, @PathVariable long serviceId, SessionIdentity identity) {
        projectAssignmentService.assign(projectId, serviceId, identity);
    }

    @DeleteMapping("/{projectId}/services/{serviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeService(@PathVariable long projectId, @PathVariable long serviceId, SessionIdentity identity) {
        projectAssignmentService.remove(projectId, serviceId, identity);
    }
}
