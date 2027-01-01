package io.github.prottayray.guardian.server.mcp;

import io.github.prottayray.guardian.server.requestdto.CheckFlowRequest;
import io.github.prottayray.guardian.server.requestdto.ConnectServiceRequest;
import io.github.prottayray.guardian.server.requestdto.ExplainFlowRequest;
import io.github.prottayray.guardian.server.requestdto.FindFlowsRequest;
import io.github.prottayray.guardian.server.requestdto.FlowGuideRequest;
import io.github.prottayray.guardian.server.requestdto.PublishFlowRequest;
import io.github.prottayray.guardian.server.requestdto.ReadAuditLogRequest;
import io.github.prottayray.guardian.server.requestdto.SaveDraftRequest;
import io.github.prottayray.guardian.server.service.AgentAuditService;
import io.github.prottayray.guardian.server.service.AgentDraftService;
import io.github.prottayray.guardian.server.service.AgentExplanationService;
import io.github.prottayray.guardian.server.service.AgentOverviewService;
import io.github.prottayray.guardian.server.service.AgentPublicationService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/*
 * Everything that coding agents can do. There is deliberately no tool for what runs in protected environments, for accounts, access
 * and credentials, and for deleting. A tool never returns a secret or an email address. The audit log needs an administrator who
 * allowed it for the token.
 */
@Component
@RequiredArgsConstructor
public class AgentTools {

    private final AgentOverviewService overview;
    private final AgentExplanationService explanations;
    private final AgentDraftService drafts;
    private final AgentPublicationService publications;
    private final AgentAuditService auditLog;
    private final JsonMapper json;

    public List<AgentTool<?>> all() {
        String flowGuide = read("flow-guide.md");
        String connectGuide = read("connect-guide.md");
        return List.of(
                new AgentTool<>("find_flows", define("find_flows"), FindFlowsRequest.class, overview::find),
                new AgentTool<>(
                        "explain_flow", define("explain_flow"), ExplainFlowRequest.class, explanations::explain, true),
                new AgentTool<>(
                        "flow_guide", define("flow_guide"), FlowGuideRequest.class, (request, caller) -> flowGuide),
                new AgentTool<>("check_flow", define("check_flow"), CheckFlowRequest.class, drafts::check, true),
                new AgentTool<>("save_draft", define("save_draft"), SaveDraftRequest.class, drafts::saveDraft, true),
                new AgentTool<>(
                        "publish_flow", define("publish_flow"), PublishFlowRequest.class, publications::publish, true),
                new AgentTool<>(
                        "connect_service",
                        define("connect_service"),
                        ConnectServiceRequest.class,
                        (request, caller) -> overview.setup(request, connectGuide, caller)),
                new AgentTool<>("read_audit_log", define("read_audit_log"), ReadAuditLogRequest.class, auditLog::read));
    }

    private ToolDefinition define(String name) {
        return json.readValue(read(name + ".json"), ToolDefinition.class);
    }

    private static String read(String file) {
        try {
            return new ClassPathResource("mcp/" + file).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
