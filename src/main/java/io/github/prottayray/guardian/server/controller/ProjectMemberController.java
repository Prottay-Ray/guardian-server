package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.GrantAccessRequest;
import io.github.prottayray.guardian.server.responsedto.AccessListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberCandidateListResponse;
import io.github.prottayray.guardian.server.responsedto.MemberListResponse;
import io.github.prottayray.guardian.server.service.AccessListService;
import io.github.prottayray.guardian.server.service.ProjectMemberService;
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

@RestController
@RequestMapping(ApiPaths.PROJECT_MEMBERS)
@RequiredArgsConstructor
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;
    private final AccessListService accessListService;

    @GetMapping("/members")
    MemberListResponse list(@PathVariable long projectId, SessionIdentity identity) {
        return projectMemberService.list(projectId, identity);
    }

    @GetMapping("/access")
    AccessListResponse listAccess(@PathVariable long projectId, SessionIdentity identity) {
        return accessListService.ofProject(projectId, identity);
    }

    @PutMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void grant(
            @PathVariable long projectId,
            @PathVariable long userId,
            @Valid @RequestBody GrantAccessRequest request,
            SessionIdentity identity) {
        projectMemberService.grant(projectId, userId, request.accessLevel(), identity);
    }

    @DeleteMapping("/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable long projectId, @PathVariable long userId, SessionIdentity identity) {
        projectMemberService.revoke(projectId, userId, identity);
    }

    @GetMapping("/member-candidates")
    MemberCandidateListResponse findCandidates(
            @PathVariable long projectId,
            @RequestParam @NotBlank @Size(max = Limits.NAME_LENGTH) String query,
            SessionIdentity identity) {
        return projectMemberService.findCandidates(projectId, query, identity);
    }
}
