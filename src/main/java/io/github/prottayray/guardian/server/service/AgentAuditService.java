package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.ReadAuditLogRequest;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgentAuditService {

    // An agent has to read everything that it receives.
    private static final int ENTRIES = 20;

    private final AuditQueryService auditQueries;

    public CursorPageResponse<AuditEventResponse> read(ReadAuditLogRequest request, Caller caller) {
        requireAuditLog(caller);
        log.debug("Agent token {} reads the audit log", caller.agentTokenId());
        return auditQueries.list(request.toFilter(), new CursorPageRequest(request.cursor(), ENTRIES), caller);
    }

    // The person may have lost the role since they created the token.
    private static void requireAuditLog(Caller caller) {
        if (!caller.admin()) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Only administrators can read the audit log, and the user is none. Ask them to get what you need "
                            + "from an administrator");
        }
        if (caller.agent() == null || !caller.agent().readsAuditLog()) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "This token cannot read the audit log, and a token never gets more rights later. Ask the user to "
                            + "create a new token in the console or to connect you again, and to allow reading the "
                            + "audit log there. They can also read it in the console themselves");
        }
    }
}
