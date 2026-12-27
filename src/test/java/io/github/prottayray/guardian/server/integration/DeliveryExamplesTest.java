package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.InstanceState;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.repository.InstanceStateRepository;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/*
 * The flows of delivery-examples.json are created here, and the answers to an SDK have to be the ones in the file. SDKs
 * test against the same file, so neither side can change the delivery alone.
 */
class DeliveryExamplesTest extends FlowIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final JsonNode EXAMPLES = readExamples();

    @Autowired
    private InstanceStateRepository states;

    // From the IDs in the file to those in the database, and back.
    private final Map<String, ApiClient.Response> versions = new HashMap<>();
    private final Map<String, String> exampleIds = new HashMap<>();
    private ApiClient.Response credential;
    private long paymentService;

    @BeforeEach
    void createExamples() {
        paymentService = createService("payment");
        for (JsonNode version : EXAMPLES.path("versions").get(0).path("answer").path("items")) {
            create(version);
        }
        credential = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
        // Versions wait for this instance.
        sdk(null).pull(null);
        for (JsonNode flow : EXAMPLES.path("settings").get(0).path("answer").path("flows")) {
            publish(flow);
        }
    }

    @Test
    void whenSettingsArePulled_thenAnswerIsTheExample() {
        for (JsonNode example : EXAMPLES.path("settings")) {
            JsonNode expected = example.path("answer");
            JsonNode audience = expected.path("audienceId");
            expected.path("flows").forEach(this::startWhenPublished);

            ObjectNode answer = (ObjectNode)
                    named(sdk(audience.isNull() ? null : audience.asString()).pull(null));

            assertThat(answer.path("snapshotId").asString()).matches("[0-9a-f]{64}");
            answer.set("snapshotId", expected.path("snapshotId"));
            copyTime("deliveredAt", expected, answer);
            assertSame(answer, expected);
        }
    }

    @Test
    void whenVersionsAreLoaded_thenAnswerIsTheExample() {
        for (JsonNode example : EXAMPLES.path("versions")) {
            Object[] ids = example.path("ids")
                    .valueStream()
                    .map(id -> randomId(versions.get(id.asString())))
                    .toArray();

            assertSame(named(sdk(null).load(ids)), example.path("answer"));
        }
    }

    @Test
    void whenRequestIsRefused_thenAnswerIsTheExample() {
        List<ApiClient.Response> refused = List.of(
                anonymous().get("/sdk/v1/flows"),
                sdk(null).load("7"),
                sdk(null).report("{\"serverSideStorage\":\"REDIS\",\"versions\":[{\"flowVersionId\":\"7\"}]}"));
        SoftAssertions.assertSoftly(all -> {
            for (int index = 0; index < refused.size(); index++) {
                JsonNode example = EXAMPLES.path("errors").path(index);
                all.assertThat(refused.get(index).status())
                        .isEqualTo(example.path("status").asInt());
                all.assertThat(refused.get(index).json()).isEqualTo(example.path("answer"));
            }
        });
        assertThat(EXAMPLES.path("errors").size()).isEqualTo(refused.size());
    }

    @Test
    void whenStateIsReported_thenEveryExampleIsStored() {
        // Reports of an instance that never asked for the settings are ignored.
        sdk(null).pull(null);
        for (JsonNode example : EXAMPLES.path("instanceStates")) {
            String request = example.path("request").toString();
            for (Map.Entry<String, ApiClient.Response> version : versions.entrySet()) {
                request = request.replace(version.getKey(), randomId(version.getValue()));
            }
            assertThat(sdk(null).report(request).status()).isEqualTo(204);
            assertStored(JSON.readTree(request));
        }
    }

    // A field that the server does not know is accepted too, so the status alone says little.
    private void assertStored(JsonNode request) {
        InstanceState stored = states.find(new ServiceEnvironment(serviceId, DEVELOPMENT), List.of("instance-1"))
                .get(0);
        List<InstanceState.VersionState> expected = request.path("versions")
                .valueStream()
                .map(version -> new InstanceState.VersionState(
                        UUID.fromString(version.path("flowVersionId").asString()),
                        version.path("problem").asStringOpt().orElse(null),
                        version.has("usesOlderVersion")
                                ? version.path("usesOlderVersion").asBoolean()
                                : null,
                        version.path("monitoredByService").asBoolean(false),
                        version.path("unhandledStageKeys")
                                .valueStream()
                                .map(key -> UUID.fromString(key.asString()))
                                .toList()))
                .toList();
        assertThat(stored.versions()).isEqualTo(expected);
        assertThat(stored.serverSideStorage())
                .isEqualTo(request.path("serverSideStorage").asStringOpt().orElse(null));
    }

    // The flows come one after another, and their versions in the order of the numbers.
    private void create(JsonNode example) {
        ObjectNode content = (ObjectNode) example.deepCopy();
        content.remove(List.of("flowVersionId", "version", "requires"));
        content.path("stages").forEach(stage -> complete((ObjectNode) stage));
        FlowGraph graph = JSON.treeToValue(content, FlowGraph.class);
        long flowId = flowOf(example.path("flowVersionId").asString());
        ApiClient.Response version = example.path("version").asInt() == 1
                ? finalizeNewFlow(nameOf(flowId), graph)
                : finalizeNextVersion(flowId, graph);
        assertThat(version.json().path("flowId").asLong()).isEqualTo(flowId);
        remember(example.path("flowVersionId").asString(), version);
    }

    // Adds what an SDK does not get.
    private void complete(ObjectNode stage) {
        stage.put("serviceId", "booking".equals(stage.path("serviceName").asString()) ? serviceId : paymentService);
        stage.remove("serviceName");
        JsonNode leftOut = EXAMPLES.path("leftOut").path(stage.path("stageKey").asString());
        for (String field : leftOut.propertyNames()) {
            String part = field.endsWith("Validator") ? "validator" : "identifier";
            ((ObjectNode) stage.path(part)).set(field, leftOut.path(field));
        }
    }

    private static long flowOf(String versionId) {
        return EXAMPLES.path("settings")
                .get(0)
                .path("answer")
                .path("flows")
                .valueStream()
                .filter(flow -> flow.path("versionIds").toString().contains(versionId))
                .findFirst()
                .orElseThrow()
                .path("id")
                .asLong();
    }

    private void publish(JsonNode flow) {
        long flowId = flow.path("id").asLong();
        JsonNode previous = flow.path("previousVersionId");
        for (String field : List.of("previousVersionId", "publishedVersionId", "nextVersionId")) {
            if (!flow.path(field).isNull()) {
                String version = flow.path(field).asString();
                if (!versions.containsKey(version)) {
                    remember(version, withoutCaller(flowId, previous.asString()));
                }
                publish(versions.get(version));
                if (!"nextVersionId".equals(field)) {
                    start(flowId);
                }
            }
        }
        apply(flow);
        // What the version that waits brings along.
        if ("Booking".equals(flow.path("name").asString())) {
            change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        }
    }

    private void startWhenPublished(JsonNode flow) {
        long flowId = flow.path("id").asLong();
        boolean waits = "WAITING"
                .equals(setting(flowId, DEVELOPMENT).path("start").path("state").asString());
        if (waits && flow.path("nextVersionId").isNull()) {
            start(flowId);
            apply(flow);
        }
    }

    private void start(long flowId) {
        JsonNode setting = setting(flowId, DEVELOPMENT);
        ApiClient.Response started = admin.post(
                settings(flowId, DEVELOPMENT) + "/" + setting.path("id").asLong() + "/start",
                Map.of("revision", setting.path("revision").asLong()));
        assertThat(started.status()).isEqualTo(200);
    }

    private void apply(JsonNode flow) {
        long flowId = flow.path("id").asLong();
        Map<String, Object> state =
                Map.of("enforcementMode", flow.path("enforcementMode"), "enabled", flow.path("enabled"));
        assertThat(change(flowId, setting(flowId, DEVELOPMENT), state).status()).isEqualTo(200);
    }

    // The next version of a flow, in which only the other service has stages.
    private ApiClient.Response withoutCaller(long flowId, String exampleId) {
        ApiClient.Response before = versions.get(exampleId);
        String graph = admin.get("/api/v1/flows/" + flowId + "/versions/"
                        + before.json().path("id").asLong())
                .json()
                .path("graph")
                .toString()
                .replace("\"serviceId\":1,", "\"serviceId\":2,");
        return finalizeNextVersion(flowId, JSON.readValue(graph, FlowGraph.class));
    }

    private void remember(String exampleId, ApiClient.Response version) {
        versions.put(exampleId, version);
        exampleIds.put(randomId(version), exampleId);
    }

    private static String nameOf(long flowId) {
        return EXAMPLES.path("settings")
                .get(0)
                .path("answer")
                .path("flows")
                .valueStream()
                .filter(flow -> flow.path("id").asLong() == flowId)
                .map(flow -> flow.path("name").asString())
                .findFirst()
                .orElseThrow();
    }

    private JsonNode named(ApiClient.Response response) {
        assertThat(response.status()).isEqualTo(200);
        String text = response.text();
        for (Map.Entry<String, String> id : exampleIds.entrySet()) {
            text = text.replace(id.getKey(), id.getValue());
        }
        return JSON.readTree(text);
    }

    private static void copyTime(String field, JsonNode expected, ObjectNode answer) {
        assertThat(answer.path(field).asString()).matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d(\\.\\d+)?Z");
        answer.set(field, expected.path(field));
    }

    // As text, so that a difference is easy to see.
    private static void assertSame(JsonNode answer, JsonNode expected) {
        assertThat(answer.toPrettyString()).isEqualTo(expected.toPrettyString());
    }

    private SdkClient sdk(String audienceId) {
        return new SdkClient(anonymous(), credential, audienceId);
    }

    private static JsonNode readExamples() {
        InputStream file = DeliveryExamplesTest.class.getResourceAsStream("/delivery-examples.json");
        assertThat(file).isNotNull();
        return JSON.readTree(file);
    }
}
