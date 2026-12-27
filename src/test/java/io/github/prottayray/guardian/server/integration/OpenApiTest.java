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
import java.util.stream.Stream;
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
        assertThat(nullableFields("FlowListItemResponse")).containsExactlyInAnyOrder("description", "health");
        assertThat(nullableFields("FlowSettingResponse"))
                .containsExactlyInAnyOrder("publishedByName", "publishedByAgent", "modifiedByName", "modifiedByAgent");
        assertThat(nullableFields("PasswordLinkResponse")).containsExactly("url");
        assertThat(nullableFields("StageNode"))
                .containsExactlyInAnyOrder(
                        "serviceId", "name", "storagePolicy", "ttlMs", "contextWhitelist", "identifier", "validator");
        assertThat(properties("StageNode").path("storagePolicy").path("enum").toString())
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

        assertMatches("/api/v1/audit-events", admin.get("/api/v1/audit-events"));
        assertMatches("/api/v1/users", admin.get("/api/v1/users"));
        assertMatches("/api/v1/services", admin.get("/api/v1/services"));
        assertMatches("/api/v1/services/{serviceId}/credentials", admin.get(credentials));
        assertMatches("/api/v1/environments", admin.get("/api/v1/environments"));
        assertMatches("/api/v1/environments/{id}/audiences", admin.get("/api/v1/environments/1/audiences"));
        assertMatches("/api/v1/flows", admin.get("/api/v1/flows?limit=1"));
        assertMatches("/api/v1/flows", admin.get("/api/v1/flows"));
        createToken(admin, Map.of("flowIds", List.of(1)));
        assertMatches("/api/v1/agent-tokens", admin.get("/api/v1/agent-tokens"));
        assertMatches("/api/v1/editor-sessions", admin.get("/api/v1/editor-sessions"));
    }

    @Test
    void whenInstanceIsConnected_thenWhatItGetsAndSaysMatchesTheDocument() {
        publish(finalizeNewFlow("Booking", BookingFlow.graph(serviceId)));
        String credentials = "/api/v1/services/" + serviceId + "/credentials";
        SdkClient sdk = new SdkClient(anonymous(), admin.post(credentials, IN_DEVELOPMENT));

        ApiClient.Response settings = sdk.pull(null);
        assertMatches("/sdk/v1/flows", settings);
        assertMatches(
                "/sdk/v1/flow-versions", sdk.load(versionIds(settings.json()).toArray()));
        sdk.report("{\"serverSideStorage\":null,\"versions\":[]}");
        String service = "/api/v1/services/" + serviceId;
        long flowId = settings.json().path("flows").get(0).path("id").asLong();
        assertMatches("/api/v1/services/{serviceId}/connections", admin.get(service + "/connections"));
        assertMatches(
                "/api/v1/services/{serviceId}/environments/{environmentId}/instances",
                admin.get(service + "/environments/1/instances"));
        assertMatches(
                "/api/v1/flows/{flowId}/environments/{environmentId}/rollout",
                admin.get("/api/v1/flows/" + flowId + "/environments/1/rollout"));
        assertMatches(
                "/api/v1/flows/{flowId}/environments/{environmentId}/publication-check",
                admin.get("/api/v1/flows/" + flowId + "/environments/1/publication-check?versionId="
                        + admin.get("/api/v1/flows/" + flowId)
                                .json()
                                .path("settings")
                                .get(0)
                                .path("versionId")
                                .asLong()));
    }

    @Test
    void whenEndpointIsDocumented_thenItHasStableIdAndTagAndSummary() {
        List<String> ids = operations()
                .map(operation -> operation.path("operationId").asString(""))
                .toList();

        // A generated ID ends with a number, and changes when another endpoint is added.
        assertThat(ids).doesNotHaveDuplicates().hasSizeGreaterThan(60).allMatch(id -> id.matches("[a-z][A-Za-z]+"));
        assertThat(operations()).allSatisfy(operation -> {
            assertThat(operation.path("summary").asString("")).isNotBlank();
            assertThat(operation.path("tags").toString())
                    .doesNotContain("controller")
                    .isNotEqualTo("[]");
        });
        assertThat(document.path("info").path("version").asString()).matches("\\d+\\.\\d+\\.\\d+.*");
    }

    @Test
    void whenErrorHasDetails_thenItsCodeSelectsTheSchema() {
        assertThat(properties("FlowInvalidProblem").path("code").path("enum").toString())
                .isEqualTo("[\"FLOW_INVALID\"]");
        assertThat(properties("FlowInvalidProblem")
                        .path("errors")
                        .path("items")
                        .path("$ref")
                        .asString())
                .isEqualTo(REFERENCE_PREFIX + "ValidationIssue");
        assertThat(required("FlowInvalidProblem")).contains("errors", "warnings");
        assertThat(properties("InvalidRequestProblem")
                        .path("errors")
                        .path("items")
                        .path("properties")
                        .propertyNames())
                .containsExactlyInAnyOrder("field", "message");
        assertThat(required("AccessDeniedProblem")).doesNotContain("requiredLevel");
        assertThat(properties("Problem").path("code").path("enum").toString())
                .contains("STALE_EDIT")
                .doesNotContain("FLOW_INVALID");
    }

    @Test
    void whenEndpointNeedsNoSession_thenTheDocumentSaysSo() {
        assertThat(document.path("security").toString()).isEqualTo("[{\"session\":[]}]");
        assertThat(operations()
                        .filter(operation -> operation.has("security")
                                && operation.path("security").isEmpty())
                        .map(operation -> operation.path("operationId").asString()))
                .containsExactlyInAnyOrder(
                        "login",
                        "logout",
                        "getCsrfToken",
                        "getSignInOptions",
                        "requestPasswordLink",
                        "setPassword",
                        "checkPasswordLink",
                        "startSso",
                        "endSsoSession");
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
        assertMatches(
                responseSchema("/api/v1/flows/{flowId}/versions/{versionId}/try", "post"),
                admin.post(flow + "/versions/" + published.json().path("id").asLong() + "/try", tries())
                        .json(),
                "try");
    }

    // One step that is done and one that is blocked, so that all parts of an answer are there.
    private static Map<String, Object> tries() {
        return Map.of(
                "steps",
                Stream.of("/bookings", "/bookings/complete")
                        .map(target -> Map.of("request", Map.of("method", "POST", "target", target)))
                        .toList());
    }

    private FlowGraph incompleteGraph() {
        FlowGraph graph = BookingFlow.withStage(
                BookingFlow.graph(serviceId), BookingFlow.CREATE, stage -> BookingFlow.withIdentifier(stage, null));
        return new FlowGraph(true, false, graph.stages(), List.of());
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

    private Stream<JsonNode> operations() {
        return document.path("paths").values().stream().flatMap(path -> path.values().stream());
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
