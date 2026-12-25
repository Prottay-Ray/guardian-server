package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * Only a change that starts a version checks its expressions, and has to wait when the server is busy. Switching a flow
 * off or lowering its mode is possible at any time. Not in a transaction, so that nobody waits with a connection.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowSettingService {

    private final FlowPublicationService publications;
    private final ExpressionWorkService expressionWork;

    public FlowResponse publish(long flowId, long environmentId, PublishRequest request, Caller caller) {
        return request.enabled()
                ? expressionWork.run(caller, () -> publications.publish(flowId, environmentId, request, caller))
                : publications.publish(flowId, environmentId, request, caller);
    }

    public FlowResponse update(SettingReference reference, UpdateSettingRequest request, Caller caller) {
        if (publications.mayStartVersion(reference, request)) {
            log.debug("The change of setting {} may start a version", reference.settingId());
            return expressionWork.run(caller, () -> publications.update(reference, request, caller));
        }
        return publications.update(reference, request, caller);
    }
}
