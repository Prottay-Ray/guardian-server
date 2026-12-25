package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.ImportFlowRequest;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import io.github.prottayray.guardian.server.service.FlowImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Editing sessions")
@RestController
@RequestMapping(ApiPaths.EDITOR_SESSIONS)
@RequiredArgsConstructor
public class FlowImportController {

    private final FlowImportService flowImportService;

    @PostMapping("/import")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "importFlow",
            summary = "Start to edit a flow from a file",
            description = "Reads a file that `exportVersion` returned or a person wrote, as a new flow or as the next "
                    + "draft of an existing one. The answer is an editing session with changes that are not saved. "
                    + "Mistakes in the file are in `errors`, and their `field` starts with `file`.")
    @ApiErrors({ErrorCode.NOT_FOUND, ErrorCode.SERVICE_NOT_IN_PROJECT})
    EditorSessionResponse importFile(@Valid @RequestBody ImportFlowRequest request, Caller caller) {
        return flowImportService.open(request, caller);
    }
}
