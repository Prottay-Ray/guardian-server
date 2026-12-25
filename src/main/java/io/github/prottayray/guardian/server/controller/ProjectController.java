package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CreateProjectRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateProjectRequest;
import io.github.prottayray.guardian.server.responsedto.ProjectListResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectResponse;
import io.github.prottayray.guardian.server.responsedto.ProjectServiceListResponse;
import io.github.prottayray.guardian.server.service.ProjectAssignmentService;
import io.github.prottayray.guardian.server.service.ProjectService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Projects", description = "Groups of flows, and the services that these flows may use")
@RestController
@RequestMapping(ApiPaths.PROJECTS)
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectAssignmentService projectAssignmentService;

    @GetMapping
    @Operation(operationId = "listProjects", summary = "List the projects that the caller can see")
    ProjectListResponse list(SessionIdentity identity) {
        return projectService.list(identity);
    }

    @GetMapping("/{projectId}")
    @Operation(operationId = "getProject", summary = "Get a project")
    ProjectResponse get(@PathVariable long projectId, SessionIdentity identity) {
        return projectService.get(projectId, identity);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "createProject",
            summary = "Add a project",
            description = "The caller becomes its manager.")
    ProjectResponse create(@Valid @RequestBody CreateProjectRequest request, SessionIdentity identity) {
        return projectService.create(request, identity);
    }

    @PatchMapping("/{projectId}")
    @Operation(operationId = "updateProject", summary = "Change the name or description of a project")
    ProjectResponse update(
            @PathVariable long projectId, @Valid @RequestBody UpdateProjectRequest request, SessionIdentity identity) {
        return projectService.update(projectId, request, identity);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteProject", summary = "Delete a project without flows")
    @ApiErrors({ErrorCode.PROJECT_IN_USE, ErrorCode.LAST_PROJECT})
    void delete(@PathVariable long projectId, SessionIdentity identity) {
        projectService.delete(projectId, identity);
    }

    @GetMapping("/{projectId}/services")
    @Operation(operationId = "listProjectServices", summary = "List the services that flows of a project may use")
    ProjectServiceListResponse listServices(@PathVariable long projectId, SessionIdentity identity) {
        return projectAssignmentService.list(projectId, identity);
    }

    @PutMapping("/{projectId}/services/{serviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "assignServiceToProject", summary = "Let the flows of a project use a service")
    void assignService(@PathVariable long projectId, @PathVariable long serviceId, SessionIdentity identity) {
        projectAssignmentService.assign(projectId, serviceId, identity);
    }

    @DeleteMapping("/{projectId}/services/{serviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "removeServiceFromProject", summary = "Stop the flows of a project from using a service")
    @ApiErrors(ErrorCode.SERVICE_IN_USE)
    void removeService(@PathVariable long projectId, @PathVariable long serviceId, SessionIdentity identity) {
        projectAssignmentService.remove(projectId, serviceId, identity);
    }
}
