package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.RateLimitScope;
import io.github.prottayray.guardian.server.enums.RateLimitedAction;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.requestdto.TryFlowRequest;
import io.github.prottayray.guardian.server.responsedto.TriedFlowResponse;
import io.github.prottayray.guardian.server.trial.FlowTrial;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

// Not in a transaction, so that expressions which take long do not keep a database connection.
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowTryService {

    private final EditorSessionService editorSessions;
    private final FlowQueryService flows;
    private final RateLimitService rateLimits;
    private final ExpressionWorkService expressionWork;

    public TriedFlowResponse tryWorkingCopy(UUID sessionId, TryFlowRequest request, Caller caller) {
        limit(caller);
        return expressionWork.run(caller, () -> {
            EditorSession session = editorSessions.requireEditable(sessionId, caller);
            return tryOut(session.graph(), session.editRevision(), request);
        });
    }

    public TriedFlowResponse tryVersion(long flowId, long versionId, TryFlowRequest request, Caller caller) {
        limit(caller);
        return expressionWork.run(
                caller, () -> tryOut(flows.getVersion(flowId, versionId, caller).graph(), null, request));
    }

    private void limit(Caller caller) {
        rateLimits.check(RateLimitedAction.TRY_FLOW, RateLimitScope.PERSON, Long.toString(caller.userId()));
    }

    // The steps can contain personal data, so only their number is logged.
    private static TriedFlowResponse tryOut(FlowGraph graph, @Nullable Long editRevision, TryFlowRequest request) {
        log.debug("Trying {} steps", request.steps().size());
        return new TriedFlowResponse(editRevision, FlowTrial.play(graph, request.startAfter(), request.steps()));
    }
}
