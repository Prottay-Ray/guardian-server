package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Every change to a flow, its versions or its settings holds this lock until it commits.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class FlowLockService {

    private final FlowRepository flows;
    private final AccessService access;

    public Flow lock(long flowId, AccessLevel needed, SessionIdentity caller) {
        Flow flow = flows.findByIdForUpdate(flowId).orElseThrow(() -> new ResourceNotFoundException("Flow"));
        access.requireLevel(flow, needed, caller);
        log.debug("Locked flow {}", flowId);
        return flow;
    }

    public Flow lockForChange(long flowId, AccessLevel needed, SessionIdentity caller) {
        return requireNotArchived(lock(flowId, needed, caller));
    }

    // An editing session can outlive its flow.
    public void lockForSaving(long flowId, SessionIdentity caller) {
        Flow flow = flows.findByIdForUpdate(flowId).orElseThrow(() -> new StaleEditException("The flow was deleted"));
        access.requireLevel(flow, AccessLevel.EDITOR, caller);
        requireNotArchived(flow);
    }

    private static Flow requireNotArchived(Flow flow) {
        if (flow.isArchived()) {
            throw new ApiException(ErrorCode.FLOW_ARCHIVED, "The flow is archived, restore it to change it");
        }
        return flow;
    }
}
