package io.github.prottayray.guardian.server.support;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;

public abstract class FlowIntegrationTest extends IntegrationTest {

    protected ApiClient admin;
    protected long serviceId;

    @BeforeEach
    void prepareFlows() {
        admin = signedInAs("ADMIN");
        serviceId = createService("booking");
    }

    protected long createService(String name) {
        return admin.post("/api/v1/services", Map.of("name", name))
                .json()
                .path("id")
                .asLong();
    }

    protected String openNewFlow(String name) {
        return admin.post("/api/v1/editor-sessions", Map.of("name", name))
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
        return admin.post(
                "/api/v1/flows/" + version.json().path("flowId").asLong() + "/versions/"
                        + version.json().path("id").asLong() + "/publish",
                null);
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

    protected long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    protected static String session(String id) {
        return "/api/v1/editor-sessions/" + id;
    }
}
