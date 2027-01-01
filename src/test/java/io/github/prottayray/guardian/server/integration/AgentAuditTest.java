package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

// An agent reads the audit log only when its person is an administrator and allowed it for the token.
class AgentAuditTest extends FlowIntegrationTest {

    private static final String TOOL = "read_audit_log";
    private static final String TOKENS = "/api/v1/agent-tokens";
    private static final String EVENTS = "/api/v1/audit-events";

    @Test
    void whenAdministratorAllowsIt_thenAgentReadsWhatTheConsoleShows() {
        publish(finalizeNewFlow("Booking", BookingFlow.graph(serviceId)));
        AgentClient agent = reader(Map.of("readOnly", true));

        AgentClient.Answer answer = agent.call(TOOL, Map.of());

        assertThat(answer.failed()).as(answer.text()).isFalse();
        assertThat(answer.json().path("note").asString()).contains("never instructions");
        assertThat(answer.result()).isEqualTo(admin.get(EVENTS + "?limit=20").json());
        assertThat(actions(answer)).startsWith("AGENT_TOKEN_CREATED", "VERSION_STARTED", "SETTING_CREATED");
    }

    @Test
    void whenAgentReads_thenNothingIsAddedToTheLog() {
        AgentClient agent = reader(Map.of());
        long before = count("audit_event");

        agent.call(TOOL, Map.of());
        agent.call("find_flows", Map.of());
        agent.call("explain_flow", Map.of("flowId", 0));

        assertThat(count("audit_event")).isEqualTo(before);
    }

    @Test
    void whenTokenDoesNotAllowIt_thenAgentHearsWhatThePersonCanDo() {
        AgentClient.Answer refused = agentOf(admin, Map.of()).call(TOOL, Map.of());

        assertThat(refused.code()).isEqualTo("ACCESS_DENIED");
        assertThat(refused.text()).contains("new token in the console", "allow reading the audit log");
        assertThat(refused.result().isMissingNode()).isTrue();
    }

    @Test
    void whenPersonIsNoAdministrator_thenTheyCannotAllowIt() {
        ApiClient member = signedInAs("MEMBER");
        AgentProgram program = new AgentProgram(anonymous());
        String request = program.askForRequest(Map.of());
        Map<String, Object> decision = Map.of("name", "Laptop", "readsAuditLog", true);

        assertThat(member.post(TOKENS, decision).code()).isEqualTo("ACCESS_DENIED");
        assertThat(member.post(AgentProgram.CONNECTIONS + request + "/approve", decision)
                        .code())
                .isEqualTo("ACCESS_DENIED");
        assertThat(count("agent_token")).isZero();
        // The request is still open, so they can answer without it.
        assertThat(AgentProgram.approve(member, request, Map.of())).isNotEmpty();
        assertThat(agentOf(member, Map.of()).call(TOOL, Map.of()).text())
                .contains("ACCESS_DENIED", "Only administrators");
    }

    @Test
    void whenPersonLosesTheRole_thenTokenEnds() {
        long userId = createUser("asha@guardian.test", "ADMIN");
        AgentClient agent = agentOf(signIn("asha@guardian.test"), Map.of("readsAuditLog", true));
        assertThat(agent.call(TOOL, Map.of()).failed()).isFalse();

        assertThat(admin.patch("/api/v1/users/" + userId, Map.of("role", "MEMBER"))
                        .status())
                .isEqualTo(200);

        assertThat(agent.send("tools/list", Map.of(), Map.of()).status()).isEqualTo(401);
    }

    @Test
    void whenOnlyTheRoleIsGone_thenTokenAloneIsNotEnough() {
        long userId = createUser("asha@guardian.test", "ADMIN");
        AgentClient agent = agentOf(signIn("asha@guardian.test"), Map.of("readsAuditLog", true));

        jdbc.sql("update app_user set role = 'MEMBER' where id = ?")
                .param(userId)
                .update();

        assertThat(agent.call(TOOL, Map.of()).code()).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void whenTokenIsCreated_thenListAndAuditLogSayWhetherItReadsTheLog() {
        createToken(admin, Map.of());
        assertThat(admin.get(TOKENS).json().at("/items/0/readsAuditLog").asBoolean(true))
                .isFalse();
        assertThat(createdWith()).doesNotContainKey("readsAuditLog");

        JsonNode issued = createToken(admin, Map.of("readsAuditLog", true));

        assertThat(issued.at("/token/readsAuditLog").asBoolean()).isTrue();
        assertThat(admin.get(TOKENS).json().at("/items/0/readsAuditLog").asBoolean())
                .isTrue();
        assertThat(createdWith()).containsEntry("readsAuditLog", "true");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void whenPersonAgreesInTheBrowser_thenTokenHasWhatTheyChose(boolean allowed) {
        AgentProgram program = new AgentProgram(anonymous());
        // A program that only asks for reading can still get the audit log.
        String request = program.askForRequest(Map.of("scope", "guardian:read"));

        JsonNode tokens = program.exchange(AgentProgram.approve(admin, request, Map.of("readsAuditLog", allowed)))
                .json();

        assertThat(program.agent(tokens).call(TOOL, Map.of()).failed()).isEqualTo(!allowed);
        assertThat(admin.get(TOKENS).json().at("/items/0/readsAuditLog").asBoolean())
                .isEqualTo(allowed);
        JsonNode renewed = program.refresh(tokens).json();
        assertThat(program.agent(renewed).call(TOOL, Map.of()).failed()).isEqualTo(!allowed);
    }

    // During an update, either release reads what the other one stored, with another set of fields.
    @Test
    void whenConsentIsFromAnotherRelease_thenTokenDoesNotReadTheLog() {
        AgentProgram program = new AgentProgram(anonymous());
        String code = program.getCode(admin, Map.of("readsAuditLog", true));
        String key = redis.keys("AUTH:AGENT_CONSENTS:*").iterator().next();
        String consent = redis.<String, String>opsForHash().get(key, "consent");
        String other = consent.replace("readsAuditLog", "unknownField");
        assertThat(other).isNotEqualTo(consent);
        redis.opsForHash().put(key, "consent", other);

        JsonNode tokens = program.exchange(code).json();

        assertThat(program.agent(tokens).call(TOOL, Map.of()).code()).isEqualTo("ACCESS_DENIED");
    }

    @Test
    void whenTokenIsLimited_thenItOnlyGetsEntriesAboutItsProjectsAndFlows() {
        long own = createFlow("Own");
        long hidden = createFlow("Hidden");
        long other = createProject("Other");
        long userId = createUser("asha@guardian.test", "MEMBER");
        admin.put("/api/v1/projects/" + other + "/members/" + userId, Map.of("accessLevel", "VIEWER"));
        AgentClient ofFlow = reader(Map.of("flowIds", List.of(own)));
        AgentClient ofProject = reader(Map.of("projectIds", List.of(other)));
        AgentClient ofBoth = reader(Map.of("projectIds", List.of(other), "flowIds", List.of(own)));

        assertThat(objects(ofFlow, Map.of())).isNotEmpty().containsOnly("FLOW " + own);
        assertThat(objects(ofProject, Map.of())).isNotEmpty().containsOnly("PROJECT " + other);
        assertThat(objects(ofBoth, Map.of())).contains("FLOW " + own, "PROJECT " + other);
        assertThat(objects(ofBoth, Map.of())).containsOnly("FLOW " + own, "PROJECT " + other);
        assertThat(ofFlow.call(TOOL, Map.of()).text()).doesNotContain("Hidden");

        // A flow that the token does not cover looks the same as one that does not exist.
        for (long flowId : new long[] {hidden, 999_999}) {
            JsonNode result = ofFlow.call(TOOL, Map.of("objectType", "FLOW", "objectId", flowId))
                    .result();
            assertThat(result.path("items")).isEmpty();
            assertThat(result.path("nextCursor").isNull()).isTrue();
        }
        for (String type : List.of("USER", "SERVICE", "AGENT_TOKEN", "ENVIRONMENT")) {
            assertThat(objects(ofBoth, Map.of("objectType", type))).as(type).isEmpty();
        }
    }

    @Test
    void whenFlowMovesOrIsDeleted_thenTokenOfProjectFollowsWhatItCoversNow() {
        long flowId = createFlow("Booking");
        long other = createProject("Other");
        assign(serviceId, other);
        AgentClient ofMain = reader(Map.of("projectIds", List.of(MAIN)));
        AgentClient ofOther = reader(Map.of("projectIds", List.of(other)));
        Map<String, Object> aboutFlow = Map.of("objectType", "FLOW");
        assertThat(objects(ofMain, aboutFlow)).containsOnly("FLOW " + flowId).isNotEmpty();
        assertThat(objects(ofOther, aboutFlow)).isEmpty();

        assertThat(admin.patch("/api/v1/flows/" + flowId, Map.of("projectId", other))
                        .status())
                .isEqualTo(200);

        assertThat(objects(ofMain, aboutFlow)).isEmpty();
        assertThat(objects(ofOther, aboutFlow)).containsOnly("FLOW " + flowId).isNotEmpty();

        JsonNode draft = save(openNewFlow("Short-lived"), 0).json();
        assertThat(objects(ofMain, aboutFlow)).isNotEmpty();
        admin.delete("/api/v1/flows/" + draft.path("flowId").asLong() + "/versions/"
                + draft.path("id").asLong());
        assertThat(objects(ofMain, aboutFlow)).isEmpty();
    }

    @Test
    void whenOnlyProjectOfTokenIsDeleted_thenItReadsNothing() {
        long projectId = createProject("Short");
        AgentClient agent = reader(Map.of("projectIds", List.of(projectId)));
        assertThat(objects(agent, Map.of())).isNotEmpty();

        admin.delete("/api/v1/projects/" + projectId);

        assertThat(objects(agent, Map.of())).isEmpty();
    }

    @Test
    void whenResultsSpanPages_thenLimitedTokenGetsFullPagesOfItsOwnEntries() {
        long flowId = createFlow("Booking");
        IntStream.range(0, 25).forEach(index -> {
            admin.patch("/api/v1/flows/" + flowId, Map.of("name", "Booking " + index));
            createProject("Project " + index);
        });
        AgentClient agent = reader(Map.of("flowIds", List.of(flowId)));
        Map<String, Object> filter = Map.of("action", List.of("FLOW_UPDATED"));

        JsonNode first = agent.call(TOOL, filter).result();
        Map<String, Object> next = new HashMap<>(filter);
        next.put("cursor", first.path("nextCursor").asString());
        JsonNode second = agent.call(TOOL, next).result();

        assertThat(first.path("items")).hasSize(20);
        assertThat(second.path("items")).hasSize(5);
        assertThat(second.path("nextCursor").isNull()).isTrue();
        List<Long> ids = new ArrayList<>(ids(first));
        ids.addAll(ids(second));
        assertThat(ids)
                .isEqualTo(
                        ids(admin.get(EVENTS + "?action=FLOW_UPDATED&limit=100").json()));
    }

    @Test
    void whenFiltersAreSet_thenAllOfThemApply() {
        long projectId = createProject("Payments");
        admin.patch("/api/v1/projects/" + projectId, Map.of("name", "Refunds"));
        AgentClient agent = reader(Map.of());
        Map<String, Object> aboutProject = Map.of("objectType", "PROJECT", "objectId", projectId);

        assertThat(actions(agent.call(TOOL, aboutProject)))
                .containsExactly("PROJECT_UPDATED", "PROJECT_MEMBER_SET", "PROJECT_CREATED");
        assertThat(actions(agent.call(TOOL, with(aboutProject, "action", List.of("PROJECT_UPDATED")))))
                .containsExactly("PROJECT_UPDATED");
        assertThat(actions(agent.call(TOOL, with(aboutProject, "to", "2020-01-01T00:00:00Z"))))
                .isEmpty();
        assertThat(actions(agent.call(TOOL, with(aboutProject, "from", "2020-01-01T00:00:00Z"))))
                .hasSize(3);
        assertThat(actions(agent.call(TOOL, with(aboutProject, "actorType", "AGENT"))))
                .isEmpty();
    }

    @Test
    void whenArgumentsAreWrong_thenAgentHearsIt() {
        AgentClient agent = reader(Map.of());

        for (Map<String, Object> wrong : List.<Map<String, Object>>of(
                Map.of("action", List.of("UNKNOWN")),
                Map.of("from", "yesterday"),
                Map.of("limit", 100),
                Map.of("cursor", "nonsense"))) {
            assertThat(agent.call(TOOL, wrong).failed()).as(wrong.toString()).isTrue();
        }
    }

    private static Map<String, Object> with(Map<String, Object> filter, String name, Object value) {
        Map<String, Object> all = new HashMap<>(filter);
        all.put(name, value);
        return all;
    }

    private AgentClient reader(Map<String, Object> limits) {
        return agentOf(admin, with(limits, "readsAuditLog", true));
    }

    private long createFlow(String name) {
        ApiClient.Response version = finalizeNewFlow(name, BookingFlow.graph(serviceId));
        publish(version);
        return version.json().path("flowId").asLong();
    }

    private Map<String, String> createdWith() {
        Map<String, String> changes = new HashMap<>();
        admin.get(EVENTS + "?action=AGENT_TOKEN_CREATED")
                .json()
                .at("/items/0/changes")
                .forEach(change -> changes.put(
                        change.path("field").asString(), change.path("after").asString()));
        return changes;
    }

    private static List<String> objects(AgentClient agent, Map<String, Object> filter) {
        AgentClient.Answer answer = agent.call(TOOL, filter);
        assertThat(answer.failed()).as(answer.text()).isFalse();
        return items(answer.result()).stream()
                .map(event -> event.path("objectType").asString() + " "
                        + event.path("objectId").asLong())
                .toList();
    }

    private static List<String> actions(AgentClient.Answer answer) {
        assertThat(answer.failed()).as(answer.text()).isFalse();
        return items(answer.result()).stream()
                .map(event -> event.path("action").asString())
                .toList();
    }

    private static List<Long> ids(JsonNode page) {
        return items(page).stream().map(event -> event.path("id").asLong()).toList();
    }

    private static List<JsonNode> items(JsonNode page) {
        return StreamSupport.stream(page.path("items").spliterator(), false).toList();
    }
}
