package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowSelection;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import io.github.prottayray.guardian.server.requestdto.CreateAgentTokenRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// A person can only choose for an agent what they see themselves.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgentSelectionService {

    private final AccessService access;
    private final AccessLevelService levels;
    private final FlowRepository flows;

    public void requireAllowed(CreateAgentTokenRequest request, Caller person) {
        if (request.readsAuditLog() && !person.admin()) {
            log.debug("User {} is no administrator and cannot give away the audit log", person.userId());
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED, "Only an administrator can let an agent read the audit log");
        }
        requireVisible(request.selection(), person);
    }

    // The answer does not say which flow is missing, or whether it exists.
    private void requireVisible(@Nullable FlowSelection selection, Caller person) {
        if (selection == null) {
            return;
        }
        selection.projectIds().forEach(id -> access.requireProject(id, AccessLevel.VIEWER, person));
        List<Flow> found = flows.findAllById(selection.flowIds());
        if (levels.onFlows(found, person).size() < selection.flowIds().size()) {
            log.debug("User {} does not see every flow that they chose for an agent", person.userId());
            throw new ResourceNotFoundException("Flow");
        }
    }
}
