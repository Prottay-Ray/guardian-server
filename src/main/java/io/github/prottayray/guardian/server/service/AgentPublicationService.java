package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.PublishFlowRequest;
import io.github.prottayray.guardian.server.responsedto.PublishedFlowResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/*
 * How coding agents publish. It uses the services of the console, so that the same rules, locks and entries in the audit
 * log apply.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentPublicationService {

    private final AgentPublicationWriter writer;
    private final FlowSettingService settings;

    // Finalizes the version first when it is a draft. The version then starts at once when nobody has to load it.
    public PublishedFlowResponse publish(PublishFlowRequest request, Caller caller) {
        PublishedFlowResponse published = writer.publish(request, caller);
        log.debug("Published version {} for an agent", request.versionId());
        return new PublishedFlowResponse(
                settings.startReady(published.flow(), request.environmentId(), caller),
                published.warnings(),
                published.consoleUrl());
    }
}
