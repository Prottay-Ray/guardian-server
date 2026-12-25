package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.mapper.AgentGraphMapper;
import io.github.prottayray.guardian.server.mapper.AgentIssueMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.properties.GuardianProperties;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.ExplainFlowRequest;
import io.github.prottayray.guardian.server.responsedto.ExplainedFlowResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceRolloutResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDetailResponse;
import io.github.prottayray.guardian.server.responsedto.VersionDiffResponse;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Explains one flow to coding agents, with the services of the console, so that the same rules apply.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AgentExplanationService {

    // An agent has to read everything that it receives.
    private static final int HISTORY = 10;

    private final FlowQueryService flows;
    private final FlowRolloutService rollouts;
    private final FlowValidationService validation;
    private final GuardianProperties guardian;

    public ExplainedFlowResponse explain(ExplainFlowRequest request, Caller caller) {
        FlowResponse flow = flows.get(request.flowId(), caller);
        long versionId = request.versionId() == null ? flow.newestVersion().id() : request.versionId();
        VersionDetailResponse detail = flows.getVersion(flow.id(), versionId, caller);
        VersionDiffResponse changes = request.compareWithVersionId() == null
                ? null
                : flows.diff(flow.id(), request.compareWithVersionId(), versionId, caller);
        log.debug("Explained flow {} to an agent", flow.id());
        CursorPageRequest latest = new CursorPageRequest(null, HISTORY);
        return new ExplainedFlowResponse(
                flow,
                detail.version(),
                AgentGraphMapper.toAgentGraph(detail.graph()),
                AgentIssueMapper.toResponse(
                        validation.validate(detail.graph(), flow.project().id()), Map.of()),
                changes,
                flows.listVersions(flow.id(), latest, caller).items(),
                flows.listPublications(flow.id(), null, latest, caller).items(),
                rolloutsOf(flow, caller),
                guardian.linkToFlow(flow.id()));
    }

    private Map<Long, List<ServiceRolloutResponse>> rolloutsOf(FlowResponse flow, Caller caller) {
        return flow.settings().stream()
                .map(FlowSettingResponse::environmentId)
                .distinct()
                .collect(Collectors.toMap(
                        Function.identity(),
                        environmentId ->
                                rollouts.get(flow.id(), environmentId, caller).items()));
    }
}
