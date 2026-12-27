package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.AgentGraphMapper;
import io.github.prottayray.guardian.server.mapper.AgentIssueMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.EditedVersion;
import io.github.prottayray.guardian.server.model.EditorSession;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.KeyedGraph;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.requestdto.CheckFlowRequest;
import io.github.prottayray.guardian.server.requestdto.OpenSessionRequest;
import io.github.prottayray.guardian.server.requestdto.SaveDraftRequest;
import io.github.prottayray.guardian.server.responsedto.CheckedFlowResponse;
import io.github.prottayray.guardian.server.responsedto.SavedDraftResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * How coding agents check and save flows. It uses the services of the console, so that the same rules, locks and entries in the audit
 * log apply. An agent sends a whole graph at once, so its editing session only exists for one request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AgentDraftService {

    private final AccessService access;
    private final EditorSessionFactory sessions;
    private final EditorVersionService versions;
    private final FlowValidationService validation;
    private final VersionResponseAssembler versionResponses;
    private final GuardianProperties guardian;

    @Transactional(readOnly = true)
    public CheckedFlowResponse check(CheckFlowRequest request, Caller caller) {
        long projectId = requireProject(request, caller);
        return check(AgentGraphMapper.toFlowGraph(request.graph(), FlowGraph.empty()), projectId);
    }

    // The project decides which services the flow may use.
    private long requireProject(CheckFlowRequest request, Caller caller) {
        if ((request.flowId() == null) == (request.projectId() == null)) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST,
                    "Send either flowId, to check a change of a flow, or projectId, to check a new one");
        }
        return request.flowId() == null
                ? access.requireProject(request.projectId(), AccessLevel.VIEWER, caller)
                        .getId()
                : access.requireFlow(request.flowId(), AccessLevel.VIEWER, caller)
                        .getProjectId();
    }

    public SavedDraftResponse saveDraft(SaveDraftRequest request, Caller caller) {
        requireBase(request);
        EditorSession opened = sessions.create(
                new OpenSessionRequest(
                        request.flowId(),
                        request.versionId(),
                        request.projectId(),
                        request.name(),
                        request.description()),
                caller);
        KeyedGraph keyed = AgentGraphMapper.toFlowGraph(request.graph(), opened.graph());
        EditorSession session = withKnownBase(opened, request).withGraph(keyed.graph(), opened.expiresAt());
        long projectId = session.flow().projectId();
        requireStorable(keyed, projectId);
        VersionResponse version =
                versionResponses.toResponse(versions.persist(session, FlowVersionStatus.DRAFT, caller));
        log.info("Agent token {} saved flow version {}", caller.agentTokenId(), version.id());
        Map<String, String> stageKeys = keyed.agentKeys().entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getValue, entry -> entry.getKey().toString()));
        return new SavedDraftResponse(
                version, stageKeys, check(keyed, projectId), guardian.linkToFlow(version.flowId()));
    }

    // Without the version it is based on, a draft would silently replace what somebody else did since.
    private static void requireBase(SaveDraftRequest request) {
        if (request.flowId() != null && (request.versionId() == null || request.revision() == null)) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST,
                    "To change a flow, send the versionId and the revision that explain_flow returned");
        }
    }

    // The agent must have seen the newest version, and in its current revision.
    private static EditorSession withKnownBase(EditorSession session, SaveDraftRequest request) {
        EditedVersion base = session.base();
        if (base != null && (base.id() != base.latestVersionId() || base.revision() != request.revision())) {
            throw new ApiException(
                    ErrorCode.STALE_EDIT, "The flow was changed since you read it. Read it again with explain_flow");
        }
        return session;
    }

    private void requireStorable(KeyedGraph keyed, long projectId) {
        try {
            validation.requireStorable(keyed.graph(), projectId);
        } catch (ApiException exception) {
            throw exception.getProperties().get("errors") instanceof List<?> errors
                    ? new ApiException(
                            exception.getCode(), exception.getMessage(), Map.of("errors", translate(errors, keyed)))
                    : exception;
        }
    }

    private static Object translate(List<?> errors, KeyedGraph keyed) {
        List<ValidationIssue> issues =
                errors.stream().map(ValidationIssue.class::cast).toList();
        return AgentIssueMapper.toResponse(new ValidationReport(issues, List.of()), keyed.agentKeys())
                .errors();
    }

    private CheckedFlowResponse check(KeyedGraph keyed, long projectId) {
        return AgentIssueMapper.toResponse(validation.validate(keyed.graph(), projectId), keyed.agentKeys());
    }
}
