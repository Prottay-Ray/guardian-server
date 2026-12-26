package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.SettingReference;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.PublicationCheckRequest;
import io.github.prottayray.guardian.server.requestdto.PublishFlowRequest;
import io.github.prottayray.guardian.server.requestdto.PublishRequest;
import io.github.prottayray.guardian.server.requestdto.UpdateSettingRequest;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationWarningResponse;
import io.github.prottayray.guardian.server.responsedto.PublishedFlowResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * How coding agents publish. It uses the services of the console, so that the same rules, locks and entries in the audit
 * log apply.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AgentPublicationService {

    private final EditorSessionFactory sessions;
    private final EditorVersionService versions;
    private final FlowValidationService validation;
    private final EnvironmentService environments;
    private final FlowQueryService flows;
    private final FlowPublicationService publications;
    private final PublicationWarningService warnings;
    private final GuardianProperties guardian;

    // Finalizes the version first when it is a draft. Both happen, or none.
    public PublishedFlowResponse publish(PublishFlowRequest request, Caller caller) {
        requireOpenEnvironment(request);
        EditorSession opened = sessions.create(
                new OpenSessionRequest(request.flowId(), request.versionId(), null, null, null), caller);
        VersionResponse version =
                flows.getVersion(request.flowId(), request.versionId(), caller).version();
        if (version.status() == FlowVersionStatus.DRAFT) {
            if (version.revision() != request.versionRevision()) {
                throw new ApiException(
                        ErrorCode.STALE_EDIT,
                        "The draft was changed since you read it. Read it again with explain_flow");
            }
            validation.requireFinalizable(opened.graph(), opened.flow().projectId());
            versions.persist(opened, FlowVersionStatus.FINALIZED, caller);
        }
        FlowResponse published = apply(request, flows.get(request.flowId(), caller), caller);
        log.info("Agent token {} published flow version {}", caller.agentTokenId(), request.versionId());
        List<PublicationWarningResponse> found = warnings.check(
                        request.flowId(),
                        request.environmentId(),
                        new PublicationCheckRequest(
                                request.versionId(), request.audienceIds(), request.enforcementMode()),
                        caller)
                .warnings();
        return new PublishedFlowResponse(published, found, guardian.linkToFlow(request.flowId()));
    }

    // An agent that replaces a setting has to know the one that it replaces.
    private FlowResponse apply(PublishFlowRequest request, FlowResponse flow, Caller caller) {
        List<String> audienceIds =
                request.audienceIds().stream().distinct().sorted().toList();
        return flow.settings().stream()
                .filter(setting -> setting.environmentId() == request.environmentId()
                        && setting.audienceIds().equals(audienceIds))
                .findFirst()
                .map(current -> publications.update(
                        new SettingReference(flow.id(), request.environmentId(), current.id()),
                        toUpdate(request, audienceIds),
                        caller))
                .orElseGet(() -> publications.publish(
                        flow.id(), request.environmentId(), toPublication(request, audienceIds), caller));
    }

    private static PublishRequest toPublication(PublishFlowRequest request, List<String> audienceIds) {
        return new PublishRequest(
                request.versionId(), audienceIds, request.enforcementMode(), request.enabled(), request.comment());
    }

    private static UpdateSettingRequest toUpdate(PublishFlowRequest request, List<String> audienceIds) {
        if (request.settingRevision() == null) {
            throw new ApiException(
                    ErrorCode.SETTING_EXISTS,
                    "The flow already has a setting there. To replace it, read it with explain_flow and send its "
                            + "revision as settingRevision");
        }
        return new UpdateSettingRequest(
                request.settingRevision(),
                request.versionId(),
                audienceIds,
                request.enforcementMode(),
                request.enabled(),
                request.comment());
    }

    // The access level already stops this. The answer says who can do it, and where.
    private void requireOpenEnvironment(PublishFlowRequest request) {
        if (environments.get(request.environmentId()).isProtected()) {
            throw new ApiException(
                    ErrorCode.ACCESS_DENIED,
                    "Only a person can publish to a protected environment such as Production. Ask the user to do it in the console: "
                            + guardian.linkToFlow(request.flowId()));
        }
    }
}
