package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

/*
 * An agent reaches a flow when its token covers the flow or the project, and only as far as its person does. Asha has
 * one flow of the project "Main". The flow "Hidden" is in the same project and "Elsewhere" in another one, and all
 * three check the same requests.
 */
class AgentFlowsTest extends FlowIntegrationTest {

    private static final String TOKENS = "/api/v1/agent-tokens";
    private static final Map<String, Object> EMPTY_GRAPH = Map.of("stages", List.of(), "connectors", List.of());

    private ApiClient asha;
    private long ashaId;
    private long own;
    private long hidden;
    private long elsewhere;
    private long otherProject;

    @BeforeEach
    void createFlows() {
        own = createFlow("Own");
        hidden = createFlow("Hidden");
        elsewhere = createFlow("Elsewhere");
        otherProject = createProject("Other");
        assign(serviceId, otherProject);
        move(elsewhere, otherProject);
        ashaId = createUser("asha@guardian.test", "MEMBER");
        share(own, "EDITOR");
        asha = signIn("asha@guardian.test");
    }

    @ParameterizedTest
    @CsvSource({
        "EVERYTHING, false, true",
        "EVERYTHING, true, true",
        "PROJECT, false, true",
        "PROJECT, true, true",
        "FLOW, false, true",
        "FLOW, true, true",
        "ANOTHER_FLOW, false, false",
        "ANOTHER_FLOW, true, false",
    })
    void whenPersonHasOneFlow_thenAgentReachesItOrNothing(String kind, boolean readOnly, boolean reached) {
        AgentClient agent = agentWithToken(kind, readOnly);

        assertThat(names(agent, "flows")).isEqualTo(reached ? List.of("Own") : List.of());
        assertThat(names(agent, "projects")).isEmpty();
        assertThat(agent.call("flow_guide", Map.of()).failed()).isFalse();
        assertThat(explain(agent, own)).isEqualTo(reached ? "" : "NOT_FOUND");
        assertThat(checkFlow(agent, own)).isEqualTo(reached ? "" : "NOT_FOUND");
        assertThat(connect(agent, MAIN).code()).isEqualTo(reached ? "" : "NOT_FOUND");
        String change = !reached ? "NOT_FOUND" : readOnly ? "ACCESS_DENIED" : "";
        assertThat(publish(agent, own, DEVELOPMENT).code()).isEqualTo(change);
        assertThat(saveDraft(agent, own)).isEqualTo(change);
        assertThat(publish(agent, own, PRODUCTION).code()).isEqualTo("ACCESS_DENIED");
        for (long flowId : List.of(hidden, elsewhere)) {
            assertReachesNothingOf(agent, flowId);
        }
        assertCreatesNothingIn(agent, MAIN);
        assertThat(count("flow")).isEqualTo(3);
    }

    // The person can do everything, so only the token limits the agent.
    @Test
    void whenTokenOfAdministratorIsForOneFlow_thenRestOfTheProjectStaysHidden() {
        AgentClient agent = agentOf(admin, Map.of("flowIds", List.of(own)));

        AgentClient.Answer found = agent.call("find_flows", Map.of());
        assertThat(names(agent, "flows")).containsExactly("Own");
        assertThat(names(agent, "projects")).isEmpty();
        assertThat(found.result().at("/flows/0/project/name").asString()).isEqualTo("Main");
        assertThat(found.result().at("/flows/0/accessLevel").asString()).isEqualTo("EDITOR");
        assertThat(found.text()).doesNotContain("Hidden", "Elsewhere");
        assertThat(agent.call("find_flows", Map.of("name", "Hidden")).result().path("flows"))
                .isEmpty();
        assertThat(agent.call("find_flows", Map.of("projectId", otherProject))
                        .result()
                        .path("flows"))
                .isEmpty();
        assertThat(explain(agent, own)).isEmpty();
        assertThat(connect(agent, otherProject).code()).isEqualTo("NOT_FOUND");
        for (long flowId : List.of(hidden, elsewhere)) {
            assertReachesNothingOf(agent, flowId);
        }
        assertCreatesNothingIn(agent, MAIN);
        assertThat(publish(agent, own, PRODUCTION).code()).isEqualTo("ACCESS_DENIED");
        assertThat(publish(agent, own, DEVELOPMENT).failed()).isFalse();
        assertThat(saveDraft(agent, own)).isEmpty();
    }

    @Test
    void whenPersonHasTheProject_thenTokenForItsFlowHasTheirLevelThere() {
        addToProject(otherProject, ashaId, "EDITOR");
        AgentClient editor = agentOf(asha, Map.of("flowIds", List.of(elsewhere)));
        AgentClient reader = agentOf(asha, Map.of("flowIds", List.of(elsewhere), "readOnly", true));

        assertThat(names(editor, "flows")).containsExactly("Elsewhere");
        assertThat(saveDraft(editor, elsewhere)).isEmpty();
        assertThat(saveDraft(reader, elsewhere)).isEqualTo("ACCESS_DENIED");
        changeProjectLevel("VIEWER");
        assertThat(explain(editor, elsewhere)).isEmpty();
        assertThat(saveDraft(editor, elsewhere)).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void whenTokenHasProjectAndFlow_thenItReachesBothAndNothingElse() {
        AgentClient agent = agentOf(admin, Map.of("projectIds", List.of(otherProject), "flowIds", List.of(own)));

        assertThat(names(agent, "flows")).containsExactlyInAnyOrder("Own", "Elsewhere");
        assertThat(names(agent, "projects")).containsExactly("Other");
        assertReachesNothingOf(agent, hidden);
        assertCreatesNothingIn(agent, MAIN);
        assertThat(check(agent, Map.of("projectId", otherProject)).failed()).isFalse();
    }

    @Test
    void whenAnotherFlowChecksTheRequest_thenOnlyTokenThatReachesItNamesIt() {
        AgentClient.Answer limited = publish(agentOf(admin, Map.of("flowIds", List.of(own))), own, DEVELOPMENT);
        AgentClient.Answer ofProject = publish(agentOf(admin, Map.of("projectIds", List.of(MAIN))), own, STAGING);

        // One warning for each of the five stages, because it stands for both flows.
        assertThat(limited.result().path("warnings")).hasSize(5).allSatisfy(warning -> {
            assertThat(warning.path("otherFlow").isNull()).isTrue();
            assertThat(warning.path("message").asString()).startsWith("Another flow already checks the request of ");
        });
        assertThat(limited.text()).doesNotContain("Hidden", "Elsewhere", "Other\"");
        assertThat(ofProject.result().path("warnings")).hasSize(10);
        assertThat(ofProject.text()).contains("Hidden").doesNotContain("Elsewhere", "Other\"");
    }

    // The services are what a person with one flow sees too, but not who assigned them.
    @Test
    void whenAgentHasOneFlow_thenItLearnsWhichServicesTheFlowMayUse() {
        createUnassignedService("foreign");

        AgentClient.Answer answer = agentOf(asha, Map.of("flowIds", List.of(own)))
                .call("connect_service", Map.of("projectId", MAIN, "serviceId", serviceId));

        assertThat(answer.result().path("services")).singleElement().satisfies(service -> {
            assertThat(service.path("name").asString()).isEqualTo("booking");
            assertThat(service.propertyNames()).containsExactlyInAnyOrder("serviceId", "name", "description", "status");
        });
        assertThat(answer.result().at("/connections/items")).hasSize(3);
        assertThat(answer.text()).doesNotContain("foreign", "admin@guardian.test");
    }

    @Test
    void whenPersonLosesTheFlow_thenTheirAgentLosesItAtOnceAndItsNameToo() {
        AgentClient agent = agentOf(asha, Map.of("flowIds", List.of(own)));
        assertThat(explain(agent, own)).isEmpty();

        assertThat(admin.delete(member(own)).status()).isEqualTo(204);
        admin.patch("/api/v1/flows/" + own, Map.of("name", "Secret plan"));

        assertReachesNothingOf(agent, own);
        assertThat(connect(agent, MAIN).code()).isEqualTo("NOT_FOUND");
        assertThat(names(agent, "flows")).isEmpty();
        ApiClient.Response listed = asha.get(TOKENS);
        assertThat(listed.json().at("/items/0/flows").toString())
                .isEqualTo("[{\"id\":%d,\"name\":null,\"project\":null}]".formatted(own));
        assertThat(listed.text()).doesNotContain("Secret plan", "Main");
        JsonNode forAdmin = admin.get(TOKENS + "/all").json().at("/items/0/flows/0");
        assertThat(forAdmin.path("name").asString()).isEqualTo("Secret plan");
        assertThat(forAdmin.at("/project/name").asString()).isEqualTo("Main");
        long tokenId = listed.json().at("/items/0/id").asLong();
        assertThat(asha.post(TOKENS + "/" + tokenId + "/revoke", null).text()).doesNotContain("Secret plan");
    }

    @Test
    void whenFlowMoves_thenTokenForItFollowsAndTokenForItsProjectDoesNot() {
        AgentClient ofFlow = agentOf(asha, Map.of("flowIds", List.of(own)));
        AgentClient ofProject = agentOf(admin, Map.of("projectIds", List.of(MAIN)));

        move(own, otherProject);

        assertThat(explain(ofFlow, own)).isEmpty();
        assertThat(saveDraft(ofFlow, own)).isEmpty();
        assertThat(connect(ofFlow, otherProject).failed()).isFalse();
        assertThat(connect(ofFlow, MAIN).code()).isEqualTo("NOT_FOUND");
        assertReachesNothingOf(ofFlow, elsewhere);
        assertThat(explain(ofProject, own)).isEqualTo("NOT_FOUND");
    }

    @Test
    void whenOnlyFlowOfTokenIsDeleted_thenTokenReachesNothingInstead() {
        ApiClient.Response draft = save(openNewFlow("Short"), 0);
        long flowId = draft.json().path("flowId").asLong();
        AgentClient agent = agentOf(admin, Map.of("flowIds", List.of(flowId)));
        assertThat(names(agent, "flows")).containsExactly("Short");

        assertThat(admin.delete("/api/v1/flows/" + flowId + "/versions/"
                                + draft.json().path("id").asLong())
                        .status())
                .isEqualTo(204);

        assertThat(names(agent, "flows")).isEmpty();
        assertThat(names(agent, "projects")).isEmpty();
        assertReachesNothingOf(agent, own);
        JsonNode token = admin.get(TOKENS).json().at("/items/0");
        assertThat(token.path("allFlows").asBoolean()).isFalse();
        assertThat(token.path("flows")).isEmpty();
    }

    @Test
    void whenFlowIsUnknownOrForbidden_thenAnswerIsTheSameAndThereIsNoToken() {
        ApiClient.Response forbidden = asha.post(TOKENS, Map.of("name", "x", "flowIds", List.of(own, hidden)));
        ApiClient.Response unknown = asha.post(TOKENS, Map.of("name", "x", "flowIds", List.of(own, 999)));

        assertThat(forbidden.status()).isEqualTo(404);
        assertThat(unknown.status()).isEqualTo(404);
        assertThat(forbidden.json().path("detail")).isEqualTo(unknown.json().path("detail"));
        assertThat(asha.post(TOKENS, Map.of("name", "x", "projectIds", List.of(MAIN)))
                        .status())
                .isEqualTo(404);
        for (List<Long> flowIds :
                List.of(List.<Long>of(), LongStream.rangeClosed(1, 101).boxed().toList())) {
            assertThat(asha.post(TOKENS, Map.of("name", "x", "flowIds", flowIds))
                            .status())
                    .isEqualTo(400);
        }
        assertThat(count("agent_token")).isZero();
    }

    @Test
    void whenPersonChoosesFlowInTheBrowser_thenProgramOnlyReachesThisFlow() {
        AgentProgram program = new AgentProgram(anonymous());
        String request = program.askForRequest(Map.of());
        String approve = AgentProgram.CONNECTIONS + request + "/approve";
        assertThat(asha.post(approve, Map.of("name", "x", "flowIds", List.of(hidden)))
                        .code())
                .isEqualTo("NOT_FOUND");
        assertThat(asha.post(approve, Map.of("name", "x", "flowIds", List.of())).status())
                .isEqualTo(400);

        JsonNode tokens = program.exchange(AgentProgram.approve(asha, request, Map.of("flowIds", List.of(own))))
                .json();
        share(hidden, "EDITOR");
        JsonNode renewed = program.refresh(tokens).json();

        AgentClient agent = program.agent(renewed);
        assertThat(names(agent, "flows")).containsExactly("Own");
        assertReachesNothingOf(agent, hidden);
        assertThat(saveDraft(agent, own)).isEmpty();
        JsonNode listed = asha.get(TOKENS).json().at("/items/0");
        assertThat(listed.path("allFlows").asBoolean()).isFalse();
        assertThat(listed.at("/flows/0/name").asString()).isEqualTo("Own");
    }

    @Test
    void whenTokenIsCreated_thenAuditLogSaysWhatItReaches() {
        createToken(admin, Map.of("projectIds", List.of(otherProject), "flowIds", List.of(hidden, own)));
        assertThat(auditedChanges())
                .containsEntry("projectIds", String.valueOf(otherProject))
                .containsEntry("flowIds", own + ", " + hidden)
                .doesNotContainKey("allFlows");

        createToken(admin, Map.of());
        assertThat(auditedChanges()).containsEntry("allFlows", "true").doesNotContainKeys("projectIds", "flowIds");
    }

    // Asha had more when she created the tokens. What a token names is not what it gives.
    private AgentClient agentWithToken(String kind, boolean readOnly) {
        addToProject(MAIN, ashaId, "EDITOR");
        addToProject(otherProject, ashaId, "EDITOR");
        Map<String, Object> request = new HashMap<>(
                switch (kind) {
                    case "PROJECT" -> Map.of("projectIds", List.of(MAIN));
                    case "FLOW" -> Map.of("flowIds", List.of(own));
                    case "ANOTHER_FLOW" -> Map.of("flowIds", List.of(elsewhere));
                    default -> Map.of();
                });
        request.put("readOnly", readOnly);
        AgentClient agent = agentOf(asha, request);
        jdbc.sql("delete from project_member where user_id = ?").param(ashaId).update();
        return agent;
    }

    private void assertReachesNothingOf(AgentClient agent, long flowId) {
        assertThat(explain(agent, flowId)).isEqualTo("NOT_FOUND");
        assertThat(checkFlow(agent, flowId)).isEqualTo("NOT_FOUND");
        assertThat(saveDraft(agent, flowId)).isEqualTo("NOT_FOUND");
        assertThat(publish(agent, flowId, DEVELOPMENT).code()).isEqualTo("NOT_FOUND");
    }

    private void assertCreatesNothingIn(AgentClient agent, long projectId) {
        assertThat(agent.call("save_draft", Map.of("projectId", projectId, "name", "New", "graph", EMPTY_GRAPH))
                        .code())
                .isEqualTo("NOT_FOUND");
        assertThat(check(agent, Map.of("projectId", projectId)).code()).isEqualTo("NOT_FOUND");
    }

    private static String explain(AgentClient agent, long flowId) {
        return agent.call("explain_flow", Map.of("flowId", flowId)).code();
    }

    private String checkFlow(AgentClient agent, long flowId) {
        return check(agent, Map.of("flowId", flowId)).code();
    }

    private AgentClient.Answer check(AgentClient agent, Map<String, Object> target) {
        Map<String, Object> stage = Map.of("stageKey", "pay", "serviceId", serviceId, "name", "Pay");
        Map<String, Object> arguments = new HashMap<>(target);
        arguments.put("graph", Map.of("stages", List.of(stage), "connectors", List.of()));
        return agent.call("check_flow", arguments);
    }

    private String saveDraft(AgentClient agent, long flowId) {
        JsonNode newest = newestVersion(flowId);
        return agent.call(
                        "save_draft",
                        Map.of(
                                "flowId",
                                flowId,
                                "versionId",
                                newest.path("id"),
                                "revision",
                                newest.path("revision"),
                                "graph",
                                EMPTY_GRAPH))
                .code();
    }

    private AgentClient.Answer publish(AgentClient agent, long flowId, long environmentId) {
        JsonNode newest = newestVersion(flowId);
        Map<String, Object> arguments = new HashMap<>(Map.of(
                "flowId",
                flowId,
                "versionId",
                newest.path("id"),
                "versionRevision",
                newest.path("revision"),
                "environmentId",
                environmentId,
                "enforcementMode",
                "MONITOR"));
        JsonNode current = setting(flowId, environmentId);
        if (current != null) {
            arguments.put("settingRevision", current.path("revision"));
        }
        return agent.call("publish_flow", arguments);
    }

    private static AgentClient.Answer connect(AgentClient agent, long projectId) {
        return agent.call("connect_service", Map.of("projectId", projectId));
    }

    private static List<String> names(AgentClient agent, String list) {
        return StreamSupport.stream(
                        agent.call("find_flows", Map.of()).result().path(list).spliterator(), false)
                .map(item -> item.path("name").asString())
                .toList();
    }

    private Map<String, String> auditedChanges() {
        Map<String, String> changes = new HashMap<>();
        admin.get("/api/v1/audit-events?action=AGENT_TOKEN_CREATED")
                .json()
                .at("/items/0/changes")
                .forEach(change -> changes.put(
                        change.path("field").asString(), change.path("after").asString()));
        return changes;
    }

    private JsonNode newestVersion(long flowId) {
        return admin.get("/api/v1/flows/" + flowId + "/versions").json().at("/items/0");
    }

    private long createFlow(String name) {
        ApiClient.Response version = finalizeNewFlow(name, BookingFlow.graph(serviceId));
        publish(version);
        publish(version, STAGING);
        return version.json().path("flowId").asLong();
    }

    private void move(long flowId, long projectId) {
        assertThat(admin.patch("/api/v1/flows/" + flowId, Map.of("projectId", projectId))
                        .status())
                .isEqualTo(200);
    }

    private void share(long flowId, String level) {
        assertThat(admin.put(member(flowId), Map.of("accessLevel", level)).status())
                .isBetween(200, 204);
    }

    private void changeProjectLevel(String level) {
        assertThat(admin.put("/api/v1/projects/" + otherProject + "/members/" + ashaId, Map.of("accessLevel", level))
                        .status())
                .isBetween(200, 204);
    }

    private String member(long flowId) {
        return "/api/v1/flows/" + flowId + "/members/" + ashaId;
    }
}
