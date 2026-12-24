package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateFlowRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.service.FlowQueryService;
import io.github.prottayray.guardian.server.service.FlowSearchService;
import io.github.prottayray.guardian.server.service.FlowService;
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

@RestController
@RequestMapping(ApiPaths.FLOWS)
@RequiredArgsConstructor
public class FlowController {

    private final FlowSearchService flowSearchService;
    private final FlowQueryService flowQueryService;
    private final FlowService flowService;

    @GetMapping
    CursorPageResponse<FlowResponse> list(
            @ParameterObject @Valid FlowSearchRequest search,
            @ParameterObject @Valid CursorPageRequest page,
            SessionIdentity identity) {
        return flowSearchService.search(search, page, identity);
    }

    @GetMapping("/{flowId}")
    FlowResponse get(@PathVariable long flowId, SessionIdentity identity) {
        return flowQueryService.get(flowId, identity);
    }

    @PatchMapping("/{flowId}")
    FlowResponse update(
            @PathVariable long flowId, @Valid @RequestBody UpdateFlowRequest request, SessionIdentity identity) {
        return flowService.update(flowId, request, identity);
    }

    @GetMapping("/{flowId}/publications")
    CursorPageResponse<PublicationResponse> listPublications(
            @PathVariable long flowId,
            @RequestParam(required = false) Long environmentId,
            @ParameterObject @Valid CursorPageRequest page,
            SessionIdentity identity) {
        return flowQueryService.listPublications(flowId, environmentId, page, identity);
    }
}
