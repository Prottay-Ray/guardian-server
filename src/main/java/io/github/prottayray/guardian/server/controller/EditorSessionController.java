package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.ReplaceGraphRequest;
import io.github.prottayray.guardian.server.requestdto.SaveRequest;
import io.github.prottayray.guardian.server.responsedto.EditorSessionListResponse;
import io.github.prottayray.guardian.server.responsedto.EditorSessionResponse;
import io.github.prottayray.guardian.server.responsedto.ValidationReportResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import io.github.prottayray.guardian.server.security.EditorAccess;
import io.github.prottayray.guardian.server.service.EditorSaveService;
import io.github.prottayray.guardian.server.service.EditorSessionService;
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

@RestController
@RequestMapping(ApiPaths.EDITOR_SESSIONS)
@EditorAccess
@RequiredArgsConstructor
public class EditorSessionController {

    private final EditorSessionService editorSessionService;
    private final EditorSaveService editorSaveService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    EditorSessionResponse open(@Valid @RequestBody OpenSessionRequest request, SessionIdentity identity) {
        return editorSessionService.open(request, identity.userId());
    }

    @GetMapping
    EditorSessionListResponse list(SessionIdentity identity) {
        return editorSessionService.list(identity.userId());
    }

    @GetMapping("/{id}")
    EditorSessionResponse get(@PathVariable UUID id, SessionIdentity identity) {
        return editorSessionService.get(id, identity.userId());
    }

    @PutMapping("/{id}/graph")
    EditorSessionResponse replaceGraph(
            @PathVariable UUID id, @Valid @RequestBody ReplaceGraphRequest request, SessionIdentity identity) {
        return editorSessionService.replaceGraph(id, request, identity.userId());
    }

    @PostMapping("/{id}/validate")
    ValidationReportResponse validate(@PathVariable UUID id, SessionIdentity identity) {
        return editorSessionService.validate(id, identity.userId());
    }

    @PostMapping("/{id}/save")
    VersionResponse save(@PathVariable UUID id, @Valid @RequestBody SaveRequest request, SessionIdentity identity) {
        return editorSaveService.save(id, request, identity.userId());
    }

    @PostMapping("/{id}/finalize")
    VersionResponse finalizeVersion(
            @PathVariable UUID id, @Valid @RequestBody SaveRequest request, SessionIdentity identity) {
        return editorSaveService.finalizeVersion(id, request, identity.userId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void discard(@PathVariable UUID id, SessionIdentity identity) {
        editorSessionService.discard(id, identity.userId());
    }
}
