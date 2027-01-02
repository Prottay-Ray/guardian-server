package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ExportedFile;
import io.github.prottayray.guardian.server.service.FlowFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Flow versions")
@RestController
@RequestMapping(ApiPaths.FLOW_VERSIONS)
@RequiredArgsConstructor
public class FlowFileController {

    private final FlowFileService flowFileService;

    @GetMapping("/{versionId}/file")
    @Operation(
            operationId = "exportVersion",
            summary = "Export a finalized version as a file for tests",
            description = "The flow file that guardian-spring-boot-starter-test reads, described in "
                    + "docs/reference/flow-file.md of guardian. The same version always gives the same bytes, "
                    + "until somebody renames the flow")
    @ApiResponse(
            responseCode = "200",
            description = "The file. The header Content-Disposition suggests its name, such as booking.json",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(type = "object")))
    @ApiErrors({ErrorCode.VERSION_NOT_FINALIZED, ErrorCode.FLOW_INVALID})
    ResponseEntity<String> export(@PathVariable long flowId, @PathVariable long versionId, Caller caller) {
        ExportedFile file = flowFileService.export(flowId, versionId, caller);
        String disposition =
                ContentDisposition.attachment().filename(file.name()).build().toString();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(file.content());
    }
}
