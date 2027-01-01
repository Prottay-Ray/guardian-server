package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

public abstract class FlowIntegrationTest extends IntegrationTest {

    protected ApiClient admin;
    protected long serviceId;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void prepareFlows() {
        admin = signedInAs("ADMIN");
        serviceId = createService("booking");
    }

    protected long createService(String name) {
        long id = createUnassignedService(name);
        assign(id, MAIN);
        return id;
    }

    protected long createUnassignedService(String name) {
        return admin.post("/api/v1/services", Map.of("name", name))
                .json()
                .path("id")
                .asLong();
    }

    protected void assign(long id, long projectId) {
        assertThat(admin.put("/api/v1/projects/" + projectId + "/services/" + id, null)
                        .status())
                .isEqualTo(204);
    }

    protected long createProject(String name) {
        return admin.post("/api/v1/projects", Map.of("name", name))
                .json()
                .path("id")
                .asLong();
    }

    protected String openNewFlow(String name) {
        return admin.post("/api/v1/editor-sessions", Map.of("name", name, "projectId", MAIN))
                .json()
                .path("id")
                .asString();
    }

    protected String openFlow(long flowId) {
        return admin.post("/api/v1/editor-sessions", Map.of("flowId", flowId))
                .json()
                .path("id")
                .asString();
    }

    protected ApiClient.Response putGraph(String sessionId, long editRevision, FlowGraph graph) {
        return admin.put(session(sessionId) + "/graph", Map.of("editRevision", editRevision, "graph", graph));
    }

    protected ApiClient.Response save(String sessionId, long editRevision) {
        return admin.post(session(sessionId) + "/save", Map.of("editRevision", editRevision));
    }

    protected ApiClient.Response finalizeVersion(String sessionId, long editRevision) {
        return admin.post(session(sessionId) + "/finalize", Map.of("editRevision", editRevision));
    }

    protected ApiClient.Response publish(ApiClient.Response version) {
        return publish(version, DEVELOPMENT);
    }

    // Uses the setting for the same audiences again when there is one.
    protected ApiClient.Response publish(ApiClient.Response version, long environmentId, String... audienceIds) {
        Map<String, Object> state = new HashMap<>(Map.of(
                "versionId",
                version.json().path("id").asLong(),
                "audienceIds",
                List.of(audienceIds),
                "enforcementMode",
                "MONITOR",
                "enabled",
                true));
        long flowId = version.json().path("flowId").asLong();
        JsonNode current = setting(flowId, environmentId, audienceIds);
        if (current == null) {
            return admin.post(settings(flowId, environmentId), state);
        }
        state.put("revision", current.path("revision").asLong());
        return admin.put(
                settings(flowId, environmentId) + "/" + current.path("id").asLong(), state);
    }

    protected ApiClient.Response change(long flowId, JsonNode setting, Map<String, Object> changes) {
        Map<String, Object> request = new HashMap<>();
        for (String field : List.of("revision", "versionId", "audienceIds", "enforcementMode", "enabled")) {
            request.put(field, setting.path(field));
        }
        request.putAll(changes);
        return admin.put(
                settings(flowId, setting.path("environmentId").asLong()) + "/"
                        + setting.path("id").asLong(),
                request);
    }

    protected void switchOff(long flowId) {
        assertThat(change(flowId, setting(flowId, DEVELOPMENT), Map.of("enabled", false))
                        .status())
                .isEqualTo(200);
    }

    protected static List<String> versionIds(JsonNode configuration) {
        return StreamSupport.stream(configuration.path("flows").spliterator(), false)
                .flatMap(flow -> StreamSupport.stream(flow.path("versionIds").spliterator(), false))
                .map(JsonNode::asString)
                .toList();
    }

    protected static String randomId(ApiClient.Response version) {
        return version.json().path("randomId").asString();
    }

    protected JsonNode setting(long flowId, long environmentId, String... audienceIds) {
        for (JsonNode setting : admin.get("/api/v1/flows/" + flowId).json().path("settings")) {
            List<String> audiences = new ArrayList<>();
            setting.path("audienceIds").forEach(id -> audiences.add(id.asString()));
            if (setting.path("environmentId").asLong() == environmentId && audiences.equals(List.of(audienceIds))) {
                return setting;
            }
        }
        return null;
    }

    protected static String settings(long flowId, long environmentId) {
        return "/api/v1/flows/" + flowId + "/environments/" + environmentId + "/settings";
    }

    protected ApiClient.Response finalizeNewFlow(String name, FlowGraph graph) {
        String session = openNewFlow(name);
        putGraph(session, 0, graph);
        ApiClient.Response version = finalizeVersion(session, 1);
        assertThat(version.status()).as(version.json().toString()).isEqualTo(200);
        return version;
    }

    protected ApiClient.Response finalizeNextVersion(long flowId, FlowGraph graph) {
        String session = openFlow(flowId);
        putGraph(session, 0, graph);
        ApiClient.Response version = finalizeVersion(session, 1);
        assertThat(version.status()).as(version.json().toString()).isEqualTo(200);
        return version;
    }

    protected JsonNode createToken(ApiClient person, Map<String, Object> request) {
        Map<String, Object> body = new HashMap<>(request);
        body.putIfAbsent("name", "Laptop");
        ApiClient.Response issued = person.post("/api/v1/agent-tokens", body);
        assertThat(issued.status()).as(issued.json().toString()).isEqualTo(201);
        return issued.json();
    }

    protected AgentClient agentOf(ApiClient person, Map<String, Object> request) {
        return new AgentClient(
                anonymous(), createToken(person, request).path("secret").asString());
    }

    protected RequestsInOneMoment inOneMoment() {
        return new RequestsInOneMoment(jdbc, transaction);
    }

    protected long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    protected static String session(String id) {
        return "/api/v1/editor-sessions/" + id;
    }
}
