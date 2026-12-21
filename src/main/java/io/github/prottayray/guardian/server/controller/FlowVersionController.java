package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDetailResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDiffResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.security.EditorAccess;
import io.github.prottayray.guardian.server.service.FlowPublicationService;
import io.github.prottayray.guardian.server.service.FlowQueryService;
import io.github.prottayray.guardian.server.service.FlowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.FLOW_VERSIONS)
@RequiredArgsConstructor
public class FlowVersionController {

    private final FlowQueryService flowQueryService;
    private final FlowService flowService;
    private final FlowPublicationService flowPublicationService;

    @GetMapping
    CursorPageResponse<VersionResponse> list(
            @PathVariable long flowId, @ParameterObject @Valid CursorPageRequest page) {
        return flowQueryService.listVersions(flowId, page);
    }

    @GetMapping("/diff")
    VersionDiffResponse diff(@PathVariable long flowId, @RequestParam long from, @RequestParam long to) {
        return flowQueryService.diff(flowId, from, to);
    }

    @GetMapping("/{versionId}")
    VersionDetailResponse get(@PathVariable long flowId, @PathVariable long versionId) {
        return flowQueryService.getVersion(flowId, versionId);
    }

    @DeleteMapping("/{versionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @EditorAccess
    void deleteDraft(@PathVariable long flowId, @PathVariable long versionId) {
        flowService.deleteDraft(flowId, versionId);
    }

    @PostMapping("/{versionId}/publish")
    @EditorAccess
    FlowResponse publish(@PathVariable long flowId, @PathVariable long versionId, SessionIdentity identity) {
        return flowPublicationService.publish(flowId, versionId, identity.userId());
    }
}
