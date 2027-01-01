package io.github.prottayray.guardian.server.controller;

import io.github.prottayray.guardian.server.constant.ApiPaths;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.model.ApiErrors;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.AuditFilterRequest;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.security.AdminOnly;
import io.github.prottayray.guardian.server.service.AuditQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Audit log", description = "Who did what, when and from where, for administrators")
@RestController
@RequestMapping(ApiPaths.AUDIT_EVENTS)
@AdminOnly
@RequiredArgsConstructor
public class AuditEventController {

    private final AuditQueryService auditQueryService;

    @GetMapping
    @Operation(
            operationId = "listAuditEvents",
            summary = "Search the audit log",
            description = "Newest first. All filters that are set have to match, and any of several actions.")
    @ApiErrors(ErrorCode.INVALID_CURSOR)
    CursorPageResponse<AuditEventResponse> list(
            @ParameterObject @Valid AuditFilterRequest filter,
            @ParameterObject @Valid CursorPageRequest page,
            Caller caller) {
        return auditQueryService.list(filter.toFilter(), page, caller);
    }
}
