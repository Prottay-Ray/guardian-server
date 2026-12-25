package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.ReplaceGraphRequest;
import io.github.prottayray.guardian.server.requestdto.SaveRequest;
import io.github.prottayray.guardian.server.responsedto.EditorSessionListResponse;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import io.github.prottayray.guardian.server.responsedto.ValidationReportResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.service.EditorSaveService;
import io.github.prottayray.guardian.server.service.EditorSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Editing sessions", description = "Unsaved work on a flow, which only the person who started it can see")
@RestController
@RequestMapping(ApiPaths.EDITOR_SESSIONS)
@RequiredArgsConstructor
public class EditorSessionController {

    private final EditorSessionService editorSessionService;
    private final EditorSaveService editorSaveService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "openEditorSession", summary = "Start to edit a new or existing flow")
    @ApiErrors({ErrorCode.NOT_FOUND, ErrorCode.FLOW_ARCHIVED})
    EditorSessionResponse open(@Valid @RequestBody OpenSessionRequest request, SessionIdentity identity) {
        return editorSessionService.open(request, identity);
    }

    @GetMapping
    @Operation(operationId = "listEditorSessions", summary = "List the open editing sessions of the caller")
    EditorSessionListResponse list(SessionIdentity identity) {
        return editorSessionService.list(identity);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getEditorSession", summary = "Get an editing session")
    @ApiErrors(ErrorCode.ACCESS_DENIED)
    EditorSessionResponse get(@PathVariable UUID id, SessionIdentity identity) {
        return editorSessionService.get(id, identity);
    }

    @PutMapping("/{id}/graph")
    @Operation(
            operationId = "replaceGraph",
            summary = "Store the stages and connectors of an editing session",
            description = "Every change raises the `editRevision`. Send the one that the change is based on.")
    @ApiErrors(ErrorCode.STALE_EDIT)
    EditorSessionResponse replaceGraph(
            @PathVariable UUID id, @Valid @RequestBody ReplaceGraphRequest request, SessionIdentity identity) {
        return editorSessionService.replaceGraph(id, request, identity);
    }

    @PostMapping("/{id}/validate")
    @Operation(
            operationId = "validateGraph",
            summary = "Check the graph of an editing session",
            description = "Finds what would stop it from being finalized. Changes nothing.")
    ValidationReportResponse validate(@PathVariable UUID id, SessionIdentity identity) {
        return editorSessionService.validate(id, identity);
    }

    @PostMapping("/{id}/save")
    @Operation(
            operationId = "saveDraft",
            summary = "Save an editing session as a draft",
            description = "The first save of a new flow creates the flow.")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.STALE_EDIT, ErrorCode.VERSION_NOT_DRAFT})
    VersionResponse save(@PathVariable UUID id, @Valid @RequestBody SaveRequest request, SessionIdentity identity) {
        return editorSaveService.save(id, request, identity);
    }

    @PostMapping("/{id}/finalize")
    @Operation(
            operationId = "finalizeVersion",
            summary = "Save an editing session as a finalized version",
            description = "The version can then be published and never changes again.")
    @ApiErrors({ErrorCode.FLOW_ARCHIVED, ErrorCode.STALE_EDIT, ErrorCode.VERSION_NOT_DRAFT, ErrorCode.FLOW_INVALID})
    VersionResponse finalizeVersion(
            @PathVariable UUID id, @Valid @RequestBody SaveRequest request, SessionIdentity identity) {
        return editorSaveService.finalizeVersion(id, request, identity);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "discardEditorSession", summary = "End an editing session without saving")
    void discard(@PathVariable UUID id, SessionIdentity identity) {
        editorSessionService.discard(id, identity);
    }
}
