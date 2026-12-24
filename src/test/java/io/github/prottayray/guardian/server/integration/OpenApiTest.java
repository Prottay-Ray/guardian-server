package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class OpenApiTest extends FlowIntegrationTest {

    private static final String REFERENCE_PREFIX = "#/components/schemas/";

    private JsonNode document;
    private JsonNode schemas;

    @BeforeEach
    void loadDocument() {
        document = admin.get("/v3/api-docs").json();
        schemas = document.path("components").path("schemas");
    }

    @Test
    void whenSchemaIsReturned_thenAllItsFieldsAreRequired() {
        List<String> returned = schemas.propertyNames().stream()
                .filter(name -> name.endsWith("Response")
                        || List.of("FlowGraph", "StageNode", "Connector", "ValidationIssue")
                                .contains(name))
                .toList();

        assertThat(returned).hasSizeGreaterThan(20);
        for (String name : returned) {
            assertThat(required(name))
                    .as(name)
                    .containsExactlyInAnyOrderElementsOf(properties(name).propertyNames());
        }
    }

    @Test
    void whenFieldCanBeNull_thenOnlyThatFieldIsNullable() {
        assertThat(nullableFields("FlowResponse")).containsExactly("description");
        assertThat(nullableFields("FlowSettingResponse"))
                .containsExactlyInAnyOrder("publishedByName", "modifiedByName");
        assertThat(nullableFields("PasswordLinkResponse")).containsExactly("url");
        assertThat(nullableFields("StageNode"))
                .containsExactlyInAnyOrder(
                        "serviceId",
                        "name",
                        "contextStoragePolicy",
                        "ttlMs",
                        "contextWhitelist",
                        "identifier",
                        "validator");
        assertThat(properties("StageNode")
                        .path("contextStoragePolicy")
                        .path("enum")
                        .toString())
                .isEqualTo("[\"CLIENT\",\"SERVER\",null]");
        assertThat(nullableFields("FlowGraph")).isEmpty();
    }

    @Test
    void whenSchemaIsSent_thenOptionalFieldsStayOptional() {
        assertThat(properties("ReplaceGraphRequest").path("graph").path("$ref").asString())
                .isEqualTo(REFERENCE_PREFIX + "FlowGraphInput");
        assertThat(properties("FlowGraphInput")
                        .path("stages")
                        .path("items")
                        .path("$ref")
                        .asString())
                .isEqualTo(REFERENCE_PREFIX + "StageNodeInput");
        assertThat(required("FlowGraphInput")).isEmpty();
        assertThat(required("StageNodeInput")).containsExactly("stageKey");
        assertThat(required("ValidatorSpecInput")).isEmpty();
        assertThat(required("UpdateFlowRequest")).isEmpty();
    }

    @Test
    void whenResourcesAreReturned_thenTheyMatchTheDocument() {
        publish(finalizeNewFlow("Booking", BookingFlow.graph(serviceId)));
        save(openNewFlow("Not published"), 0);
        openNewFlow("Not saved");
        createUser("viewer@guardian.test", "MEMBER");
        String credentials = "/api/v1/services/" + serviceId + "/credentials";
        SdkClient sdk = new SdkClient(anonymous(), admin.post(credentials, IN_DEVELOPMENT));

        assertMatches("/api/v1/users", admin.get("/api/v1/users"));
        assertMatches("/api/v1/services", admin.get("/api/v1/services"));
        assertMatches("/api/v1/services/{serviceId}/credentials", admin.get(credentials));
        assertMatches("/api/v1/environments", admin.get("/api/v1/environments"));
        assertMatches("/api/v1/environments/{id}/audiences", admin.get("/api/v1/environments/1/audiences"));
        assertMatches("/api/v1/flows", admin.get("/api/v1/flows?limit=1"));
        assertMatches("/api/v1/flows", admin.get("/api/v1/flows"));
        assertMatches("/api/v1/editor-sessions", admin.get("/api/v1/editor-sessions"));
        assertMatches("/sdk/v1/flow-versions", sdk.pull(null));
    }

    @Test
    void whenUserIsAdded_thenResponseMatchesTheDocument() {
        Map<String, String> user = Map.of("email", "new@guardian.test", "displayName", "New", "role", "MEMBER");

        JsonNode created = admin.post("/api/v1/users", user).json();

        assertThat(created.path("email").asString()).isEqualTo("new@guardian.test");
        assertMatches(schemas.path("InvitedUserResponse"), created, "created user");
    }

    @Test
    void whenIncompleteVersionIsReturned_thenItMatchesTheDocument() {
        ApiClient.Response published = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(published);
        long flowId = published.json().path("flowId").asLong();
        String session = openFlow(flowId);
        putGraph(session, 0, incompleteGraph());
        long draftId = save(session, 1).json().path("id").asLong();
        String flow = "/api/v1/flows/" + flowId;
        String diff = "/versions/diff?from=" + published.json().path("id").asLong() + "&to=" + draftId;

        assertMatches("/api/v1/flows/{flowId}/publications", admin.get(flow + "/publications"));
        assertMatches("/api/v1/flows/{flowId}/versions", admin.get(flow + "/versions"));
        assertMatches("/api/v1/flows/{flowId}/versions/{versionId}", admin.get(flow + "/versions/" + draftId));
        assertMatches("/api/v1/flows/{flowId}/versions/diff", admin.get(flow + diff));
        assertMatches("/api/v1/editor-sessions/{id}", admin.get(session(session)));
        assertMatches(
                responseSchema("/api/v1/editor-sessions/{id}/validate", "post"),
                admin.post(session(session) + "/validate", null).json(),
                "validate");
    }

    private FlowGraph incompleteGraph() {
        FlowGraph graph = BookingFlow.withStage(
                BookingFlow.graph(serviceId), BookingFlow.CREATE, stage -> BookingFlow.withIdentifier(stage, null));
        return new FlowGraph(true, graph.stages(), List.of());
    }

    private void assertMatches(String path, ApiClient.Response response) {
        assertThat(response.status()).as(path).isEqualTo(200);
        assertMatches(responseSchema(path, "get"), response.json(), path);
    }

    private void assertMatches(JsonNode schema, JsonNode value, String location) {
        if (value.isNull()) {
            assertThat(isNullable(schema)).as(location + " is nullable").isTrue();
            return;
        }
        JsonNode target = resolve(schema);
        if (value.isArray()) {
            value.forEach(item -> assertMatches(target.path("items"), item, location + "[]"));
        } else if (value.isObject()) {
            assertThat(value.propertyNames())
                    .as(location)
                    .containsExactlyInAnyOrderElementsOf(
                            target.path("properties").propertyNames());
            value.properties()
                    .forEach(field -> assertMatches(
                            target.path("properties").path(field.getKey()),
                            field.getValue(),
                            location + "." + field.getKey()));
        }
    }

    private JsonNode responseSchema(String path, String method) {
        JsonNode content = document.path("paths")
                .path(path)
                .path(method)
                .path("responses")
                .path("200")
                .path("content");
        return content.values().iterator().next().path("schema");
    }

    private JsonNode resolve(JsonNode schema) {
        JsonNode reference = schema.has("oneOf") ? schema.path("oneOf").get(0) : schema;
        return reference.has("$ref")
                ? schemas.path(reference.path("$ref").asString().substring(REFERENCE_PREFIX.length()))
                : reference;
    }

    private static boolean isNullable(JsonNode schema) {
        return schema.path("type").toString().contains("\"null\"")
                || schema.path("oneOf").toString().contains("\"null\"");
    }

    private JsonNode properties(String schema) {
        return schemas.path(schema).path("properties");
    }

    private List<String> required(String schema) {
        return StreamSupport.stream(schemas.path(schema).path("required").spliterator(), false)
                .map(JsonNode::asString)
                .toList();
    }

    private Collection<String> nullableFields(String schema) {
        return properties(schema).properties().stream()
                .filter(field -> isNullable(field.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }
}
