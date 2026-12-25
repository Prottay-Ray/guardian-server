package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDetailResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDiffResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.service.FlowQueryService;
import io.github.prottayray.guardian.server.service.FlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Flow versions", description = "Saved states of a flow. A finalized version never changes")
@RestController
@RequestMapping(ApiPaths.FLOW_VERSIONS)
@RequiredArgsConstructor
public class FlowVersionController {

    private final FlowQueryService flowQueryService;
    private final FlowService flowService;

    @GetMapping
    @Operation(operationId = "listVersions", summary = "List the versions of a flow, the newest first")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<VersionResponse> list(
            @PathVariable long flowId, @ParameterObject @Valid CursorPageRequest page, SessionIdentity identity) {
        return flowQueryService.listVersions(flowId, page, identity);
    }

    @GetMapping("/diff")
    @Operation(operationId = "compareVersions", summary = "Compare two versions of a flow")
    VersionDiffResponse diff(
            @PathVariable long flowId, @RequestParam long from, @RequestParam long to, SessionIdentity identity) {
        return flowQueryService.diff(flowId, from, to, identity);
    }

    @GetMapping("/{versionId}")
    @Operation(operationId = "getVersion", summary = "Get a version with its stages and connectors")
    VersionDetailResponse get(@PathVariable long flowId, @PathVariable long versionId, SessionIdentity identity) {
        return flowQueryService.getVersion(flowId, versionId, identity);
    }

    @DeleteMapping("/{versionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteDraft", summary = "Delete a draft")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.VERSION_NOT_DRAFT})
    void deleteDraft(@PathVariable long flowId, @PathVariable long versionId, SessionIdentity identity) {
        flowService.deleteDraft(flowId, versionId, identity);
    }
}
