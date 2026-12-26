package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateFlowRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowListItemResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.service.FlowListService;
import io.github.prottayray.guardian.server.service.FlowQueryService;
import io.github.prottayray.guardian.server.service.FlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Flows", description = "Business processes that Guardian enforces")
@RestController
@RequestMapping(ApiPaths.FLOWS)
@RequiredArgsConstructor
public class FlowController {

    private final FlowListService flowListService;
    private final FlowQueryService flowQueryService;
    private final FlowService flowService;

    @GetMapping
    @Operation(
            operationId = "listFlows",
            summary = "Search the flows that the caller can see",
            description =
                    "Says for each flow what does not work where it is on. The rollout of a flow has the details.")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<FlowListItemResponse> list(
            @ParameterObject @Valid FlowSearchRequest search,
            @ParameterObject @Valid CursorPageRequest page,
            Caller caller) {
        return flowListService.list(search, page, caller);
    }

    @GetMapping("/{flowId}")
    @Operation(operationId = "getFlow", summary = "Get a flow with its current settings")
    FlowResponse get(@PathVariable long flowId, Caller caller) {
        return flowQueryService.get(flowId, caller);
    }

    @PatchMapping("/{flowId}")
    @Operation(
            operationId = "updateFlow",
            summary = "Rename, describe, archive, restore or move a flow",
            description =
                    "Archiving needs the flow to be off everywhere. Moving needs its services in the new project.")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.FLOW_PUBLISHED, ErrorCode.SERVICE_NOT_IN_PROJECT})
    FlowResponse update(@PathVariable long flowId, @Valid @RequestBody UpdateFlowRequest request, Caller caller) {
        return flowService.update(flowId, request, caller);
    }

    @GetMapping("/{flowId}/publications")
    @Operation(
            operationId = "listPublications",
            summary = "List the history of the settings of a flow",
            description = "Every change of a setting adds an entry, the newest first. Entries never change.")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<PublicationResponse> listPublications(
            @PathVariable long flowId,
            @RequestParam(required = false) Long environmentId,
            @ParameterObject @Valid CursorPageRequest page,
            Caller caller) {
        return flowQueryService.listPublications(flowId, environmentId, page, caller);
    }
}
