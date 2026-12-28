package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.requestdto.CancelPublicationRequest;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.RemoveSettingRequest;
import io.github.prottayray.guardian.server.requestdto.StartVersionRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * What people do with settings. A change commits first. Then its version starts at once when nobody has to load it, for
 * which the server asks Redis outside of the transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowSettingService {

    private final FlowPublicationService publications;
    private final VersionStartService starts;
    private final PublicationCancelService cancels;
    private final WaitingVersionService waiting;
    private final FlowQueryService flows;

    public FlowResponse publish(long flowId, long environmentId, PublishRequest request, Caller caller) {
        return startReady(publications.publish(flowId, environmentId, request, caller), environmentId, caller);
    }

    public FlowResponse update(SettingReference reference, UpdateSettingRequest request, Caller caller) {
        return startReady(publications.update(reference, request, caller), reference.environmentId(), caller);
    }

    public FlowResponse remove(SettingReference reference, RemoveSettingRequest request, Caller caller) {
        return publications.remove(reference, request, caller);
    }

    public FlowResponse startAnyway(SettingReference reference, StartVersionRequest request, Caller caller) {
        return starts.startAnyway(reference, request, caller);
    }

    public FlowResponse cancel(SettingReference reference, CancelPublicationRequest request, Caller caller) {
        return startReady(cancels.cancel(reference, request, caller), reference.environmentId(), caller);
    }

    public FlowResponse startReady(FlowResponse changed, long environmentId, Caller caller) {
        boolean started = waiting.startReady(changed.id(), environmentId);
        log.debug("A version of flow {} started at once: {}", changed.id(), started);
        return started ? flows.get(changed.id(), caller) : changed;
    }
}
