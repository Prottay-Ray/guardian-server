package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.GrantAccessRequest;
import io.github.prottayray.guardian.server.responsedto.AccessListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberCandidateListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberListResponse;
import io.github.prottayray.guardian.server.service.AccessListService;
import io.github.prottayray.guardian.server.service.ProjectMemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Project access", description = "Who can see and change a project and all its flows")
@RestController
@RequestMapping(ApiPaths.PROJECT_MEMBERS)
@RequiredArgsConstructor
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;
    private final AccessListService accessListService;

    @GetMapping("/members")
    @Operation(operationId = "listProjectMembers", summary = "List the people who were added to a project")
    @ApiErrors(ErrorCode.ACCESS_DENIED)
    MemberListResponse list(@PathVariable long projectId, SessionIdentity identity) {
        return projectMemberService.list(projectId, identity);
    }

    @GetMapping("/access")
    @Operation(operationId = "listProjectAccess", summary = "List everyone who can see a project, and why")
    @ApiErrors(ErrorCode.ACCESS_DENIED)
    AccessListResponse listAccess(@PathVariable long projectId, SessionIdentity identity) {
        return accessListService.ofProject(projectId, identity);
    }

    @PutMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "setProjectMember", summary = "Add someone to a project, or change their level")
    void grant(
            @PathVariable long projectId,
            @PathVariable long userId,
            @Valid @RequestBody GrantAccessRequest request,
            SessionIdentity identity) {
        projectMemberService.grant(projectId, userId, request.accessLevel(), identity);
    }

    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "removeProjectMember", summary = "Remove someone from a project")
    void revoke(@PathVariable long projectId, @PathVariable long userId, SessionIdentity identity) {
        projectMemberService.revoke(projectId, userId, identity);
    }

    @GetMapping("/member-candidates")
    @Operation(operationId = "findProjectMemberCandidates", summary = "Find people to add to a project")
    @ApiErrors(ErrorCode.ACCESS_DENIED)
    MemberCandidateListResponse findCandidates(
            @PathVariable long projectId,
            @RequestParam @NotBlank @Size(max = Limits.NAME_LENGTH) String query,
            SessionIdentity identity) {
        return projectMemberService.findCandidates(projectId, query, identity);
    }
}
