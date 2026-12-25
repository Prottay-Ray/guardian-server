package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.TryFlowRequest;
import io.github.prottayray.guardian.server.responsedto.TriedFlowResponse;
import io.github.prottayray.guardian.server.security.ChecksExpressions;
import io.github.prottayray.guardian.server.service.FlowTryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(
        name = "Trying out flows",
        description = "Plays requests one after another, as the SDK handles them when the flow is enforced. Stores and "
                + "logs nothing of them")
@RestController
@RequiredArgsConstructor
public class FlowTryController {

    private final FlowTryService flowTryService;

    @PostMapping(ApiPaths.EDITOR_SESSIONS + "/{id}/try")
    @ChecksExpressions
    @Operation(operationId = "tryWorkingCopy", summary = "Try requests against the graph of an editing session")
    @ApiErrors({ErrorCode.TOO_MUCH_WORK, ErrorCode.RATE_LIMITED, ErrorCode.SERVER_BUSY})
    TriedFlowResponse tryWorkingCopy(@PathVariable UUID id, @Valid @RequestBody TryFlowRequest request, Caller caller) {
        return flowTryService.tryWorkingCopy(id, request, caller);
    }

    @PostMapping(ApiPaths.FLOW_VERSIONS + "/{versionId}/try")
    @ChecksExpressions
    @Operation(operationId = "tryVersion", summary = "Try requests against a version of a flow")
    @ApiErrors({ErrorCode.TOO_MUCH_WORK, ErrorCode.RATE_LIMITED, ErrorCode.SERVER_BUSY})
    TriedFlowResponse tryVersion(
            @PathVariable long flowId,
            @PathVariable long versionId,
            @Valid @RequestBody TryFlowRequest request,
            Caller caller) {
        return flowTryService.tryVersion(flowId, versionId, request, caller);
    }
}
