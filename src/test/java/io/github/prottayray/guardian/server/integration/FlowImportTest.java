package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class FlowImportTest extends FlowIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String IMPORT = "/api/v1/editor-sessions/import";
    private static final String EXAMPLE = readExample();

    @Test
    void whenExportedFileIsImported_thenItGivesTheSameFileAgain() {
        ApiClient.Response original = finalizeNewFlow(
                "Booking",
                BookingFlow.sharingRequests(BookingFlow.withConnector(
                        BookingFlow.graph(serviceId), BookingFlow.CREATE, BookingFlow.COMPLETE)));
        String file = export(original);

        ApiClient.Response asNewFlow = importFile(admin, file, Map.of("projectId", MAIN));
        ApiClient.Response copy = finalizeVersion(asNewFlow.json().path("id").asString(), 1);

        assertThat(asNewFlow.status()).as(asNewFlow.text()).isEqualTo(201);
        assertThat(copy.status()).as(copy.text()).isEqualTo(200);
        assertThat(copy.json().path("flowId").asLong())
                .isNotEqualTo(original.json().path("flowId").asLong());
        assertThat(export(copy)).isEqualTo(file);
    }

    @Test
    void whenExampleOfTheSdkIsImported_thenItCanBeFinalizedAndIsTheSame() {
        createServices();

        ApiClient.Response session =
                importFile(admin, EXAMPLE, Map.of("projectId", MAIN, "description", "From a file"));
        assertThat(session.json().path("flowName").asString()).isEqualTo("Booking");
        assertThat(session.json().path("flowDescription").asString()).isEqualTo("From a file");
        assertThat(session.json().path("graph").path("stages").findValues("positionY"))
                .extracting(JsonNode::asDouble)
                .containsExactly(0.0, 180.0);
        ApiClient.Response version = finalizeVersion(session.json().path("id").asString(), 1);

        assertThat(JSON.readTree(export(version)))
                .isEqualTo(JSON.readTree(EXAMPLE.replace("\"version\": 3,", "\"version\": 1,")));
    }

    @Test
    void whenFileDoesNotSayWhetherItSharesRequests_thenItDoesNot() {
        createServices();

        String older = EXAMPLE.replace("  \"sharesRequests\": false,\n", "");
        ApiClient.Response session = importFile(admin, older, Map.of("projectId", MAIN));

        assertThat(older).isNotEqualTo(EXAMPLE);
        assertThat(session.status()).as(session.text()).isEqualTo(201);
        assertThat(graphOf(session).sharesRequests()).isFalse();
    }

    @Test
    void whenFlowExists_thenFileBecomesItsNextDraftAndNothingElseChanges() {
        createServices();
        ApiClient.Response first = finalizeNewFlow("Reservation", graphOf(importFile(admin, EXAMPLE, inMain())));
        long flowId = first.json().path("flowId").asLong();
        jdbc.sql("alter table stage disable trigger user").update();
        jdbc.sql("update stage set position_x = 70, position_y = 900 where name = 'Pay'")
                .update();
        jdbc.sql("alter table stage enable trigger user").update();
        String changed = EXAMPLE.replace("600000", "700000").replace("\"name\": \"Booking\"", "\"name\": \"Other\"");

        ApiClient.Response session = importFile(admin, changed, Map.of("flowId", flowId));
        assertThat(count("flow_version")).isEqualTo(1);
        ApiClient.Response draft = save(session.json().path("id").asString(), 1);

        assertThat(session.json().path("flowName").asString()).isEqualTo("Reservation");
        assertThat(session.json().path("baseVersionId").asLong())
                .isEqualTo(first.json().path("id").asLong());
        JsonNode pay = session.json().path("graph").path("stages").get(1);
        assertThat(pay.path("positionX").asDouble()).isEqualTo(70);
        assertThat(pay.path("positionY").asDouble()).isEqualTo(900);
        assertThat(pay.path("validator").path("delayMaxMs").asLong()).isEqualTo(700_000);
        assertThat(draft.json().path("version").asInt()).isEqualTo(2);
        assertThat(draft.json().path("status").asString()).isEqualTo("DRAFT");
        assertThat(admin.get("/api/v1/flows/" + flowId).json().path("name").asString())
                .isEqualTo("Reservation");
    }

    @Test
    void whenFileIsImported_thenNothingIsStoredUntilThePersonSaves() {
        createServices();
        long events = count("audit_event");

        importFile(admin, EXAMPLE, inMain());

        assertThat(count("flow")).isZero();
        assertThat(count("audit_event")).isEqualTo(events);
        JsonNode open =
                admin.get("/api/v1/editor-sessions").json().path("items").get(0);
        assertThat(open.path("hasUnsavedChanges").booleanValue()).isTrue();
    }

    @Test
    void whenFlowHasMistakes_thenTheEditorFindsThemAsAlways() {
        createServices();
        String broken = EXAMPLE.replace("request.path == '/payments'", "request.path == '//payments'");

        String session = importFile(admin, broken, inMain()).json().path("id").asString();

        JsonNode errors =
                admin.post(session(session) + "/validate", null).json().path("errors");
        assertThat(errors.size()).isEqualTo(1);
        assertThat(errors.get(0).path("message").asString()).contains("two slashes in a row");
        assertThat(finalizeVersion(session, 1).code()).isEqualTo("FLOW_INVALID");
    }

    @Test
    void whenPathHasPlaceholder_thenImportedFlowCannotBeFinalized() {
        createServices();
        String broken = EXAMPLE.replace("request.path == '/payments'", "request.path == '/bookings/:id/payment'");

        String session = importFile(admin, broken, inMain()).json().path("id").asString();

        JsonNode answer = finalizeVersion(session, 1).json();
        assertThat(answer.path("code").asString()).isEqualTo("FLOW_INVALID");
        assertThat(answer.path("errors")).hasSize(1);
        assertThat(answer.path("errors").get(0).path("field").asString()).isEqualTo("identifier.requestMatcher");
    }

    @Test
    void whenKeysAreWrittenByHand_thenTheSameFileGivesTheSameStages() {
        createServices();
        String byHand = EXAMPLE.replace("10000000-0000-4000-8000-000000000001", "create")
                .replace("10000000-0000-4000-8000-000000000002", "1-1-1-1-1");

        JsonNode first = importFile(admin, byHand, inMain()).json().path("graph");
        JsonNode second = importFile(admin, byHand, inMain()).json().path("graph");

        assertThat(first).isEqualTo(second);
        assertThat(first.path("connectors").get(0).path("fromStageKey"))
                .isEqualTo(first.path("stages").get(0).path("stageKey"));
        assertThat(first.path("stages").get(1).path("stageKey").asString()).hasSize(36);
    }

    @Test
    void whenServicesAreMissing_thenAllAreNamedAndOneOfAnotherProjectLooksTheSame() {
        long other = createProject("Other");
        long foreign = createUnassignedService("payment-service");
        assign(foreign, other);
        ApiClient editor = signedInAs("EDITOR");

        ApiClient.Response refused = importFile(editor, EXAMPLE, inMain());
        ApiClient.Response withForeignId = importFile(
                editor,
                EXAMPLE,
                Map.of(
                        "projectId",
                        MAIN,
                        "services",
                        Map.of("booking-service", serviceId, "payment-service", foreign)));
        ApiClient.Response withUnknownId = importFile(
                editor,
                EXAMPLE,
                Map.of("projectId", MAIN, "services", Map.of("booking-service", serviceId, "payment-service", 999)));

        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("SERVICE_NOT_IN_PROJECT");
        assertThat(namesIn(refused)).containsExactly("booking-service", "payment-service");
        assertThat(namesIn(withForeignId)).containsExactly("payment-service");
        assertThat(withForeignId.text()).isEqualTo(withUnknownId.text());
        assertThat(editor.get("/api/v1/editor-sessions").json().path("items")).isEmpty();
    }

    @Test
    void whenServicesAreChosen_thenTheyReplaceTheNamesOfTheFile() {
        long payments = createService("payments");

        ApiClient.Response session = importFile(
                admin,
                EXAMPLE,
                Map.of(
                        "projectId",
                        MAIN,
                        "name",
                        "Copy",
                        "services",
                        Map.of("booking-service", serviceId, "payment-service", payments)));
        ApiClient.Response misspelled =
                importFile(admin, EXAMPLE, Map.of("projectId", MAIN, "services", Map.of("bokking", serviceId)));

        assertThat(session.status()).as(session.text()).isEqualTo(201);
        assertThat(session.json().path("flowName").asString()).isEqualTo("Copy");
        assertThat(session.json().path("graph").path("stages").findValues("serviceId"))
                .extracting(JsonNode::asLong)
                .containsExactly(serviceId, payments);
        assertThat(misspelled.status()).isEqualTo(400);
        assertThat(problemsOf(misspelled)).containsExactly("services.bokking is not a service of the file");
    }

    @Test
    void whenCallerCannotEdit_thenImportIsRefused() {
        createServices();
        long flowId = finalizeNewFlow("Booking", BookingFlow.graph(serviceId))
                .json()
                .path("flowId")
                .asLong();
        ApiClient viewer = signedInAs("VIEWER");
        ApiClient member = signedInAs("MEMBER");

        assertThat(importFile(viewer, EXAMPLE, inMain()).status()).isEqualTo(403);
        assertThat(importFile(viewer, EXAMPLE, Map.of("flowId", flowId)).status())
                .isEqualTo(403);
        assertThat(importFile(member, EXAMPLE, inMain()).status()).isEqualTo(404);
        assertThat(importFile(member, EXAMPLE, Map.of("flowId", flowId)).status())
                .isEqualTo(404);
        assertThat(importFile(signedInAs("EDITOR"), EXAMPLE, inMain()).status()).isEqualTo(201);
    }

    @Test
    void whenTargetIsUnclear_thenImportIsRefused() {
        assertThat(importFile(admin, EXAMPLE, Map.of()).status()).isEqualTo(400);
        assertThat(importFile(admin, EXAMPLE, Map.of("flowId", 1, "projectId", MAIN))
                        .status())
                .isEqualTo(400);
        assertThat(importFile(admin, EXAMPLE, Map.of("flowId", 1, "name", "Other"))
                        .status())
                .isEqualTo(400);
    }

    // Each replaces a part of the example. The message has to name the place.
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
                    "formatVersion": 1 | "formatVersion": 2 | file.formatVersion must be 1
                    "formatVersion": 1 | "formatVersion": "1" | file.formatVersion must be 1
                    "formatVersion": 1, | `` | file.formatVersion must be 1
                    "formatVersion": 1, | "formatVersion": 2, "new": 1, | file.formatVersion must be 1
                    "ttlMs": 1800000 | "ttl": 1800000 | file.stages[0].ttl is not a known field
                    "ttlMs": 1800000 | "ttlMs": "1800000" | file.stages[0].ttlMs is not a valid value
                    "ttlMs": 1800000 | "ttlMs": 1.5 | file.stages[0].ttlMs is not a valid value
                    "ttlMs": 1800000 | "ttlMs": 99999999999999999999 | file.stages[0].ttlMs is not a valid value
                    "contextKeys": [ | "contextWhitelist": [ | file.stages[0].contextWhitelist is not a known field
                    "storagePolicy": "CLIENT" | "type": "API" | file.stages[0].type is not a known field
                    "storagePolicy": "CLIENT" | "storagePolicy": 0 | file.stages[0].storagePolicy is not a valid value
                    "resolutionPolicy": "INITIALIZE" | "resolutionPolicy": "START" | file.stages[0].identifier.resolutionPolicy is not a valid
                    "delayMinMs": 0 | "delay": 0 | file.stages[1].validator.delay is not a known field
                    "name": "Pay" | "name": " " | file.stages[1].name must not be blank
                    "service": "payment-service", | `` | file.stages[1].service must not be blank
                    "contextPropagationEnabled": true, | `` | file.contextPropagationEnabled must not be null
                    "bookingId", "price" | "bookingId", null | file.stages[0].contextKeys[1]
                    "toStageKey": "10000000-0000-4000-8000-000000000002" | "toStageKey": "pay" | file.connectors[0].toStageKey is not the key of a stage
                    "stageKey": "10000000-0000-4000-8000-000000000002" | "stageKey": "10000000-0000-4000-8000-000000000001" | file.stages[1].stageKey is the key of another stage
                    "name": "Pay", | "name": "Pay", "name": "Pay twice", | file is not valid JSON, or has the same field twice. See line 2
                    "name": "Pay", | "name": "Pay | file is not valid JSON
                    """)
    void whenFileHasMistake_thenAnswerNamesItsPlace(String part, String replacement, String problem) {
        createServices();
        assertThat(EXAMPLE).contains(part);
        int position = EXAMPLE.lastIndexOf(part);
        String broken = EXAMPLE.substring(0, position) + replacement + EXAMPLE.substring(position + part.length());

        ApiClient.Response refused = importFile(admin, broken, inMain());

        assertThat(refused.status()).as(refused.text()).isEqualTo(400);
        assertThat(problemsOf(refused)).anySatisfy(text -> assertThat(text).startsWith(problem));
        assertThat(refused.text()).doesNotContain("jackson", "java", "guardian.server");
        assertThat(admin.get("/api/v1/editor-sessions").json().path("items")).isEmpty();
    }

    @Test
    void whenFileIsNoFlowOrTooLarge_thenItIsRefused() {
        String deep = "[".repeat(100_000) + "]".repeat(100_000);
        List<String> texts = List.of(
                "[]",
                "null",
                "1",
                "<flow/>",
                EXAMPLE + "{}",
                deep,
                EXAMPLE.replace("\"price\"", "\"price\", " + "[".repeat(50) + "]".repeat(50)),
                EXAMPLE.replace("1800000", "1".repeat(5000)));

        for (String text : texts) {
            ApiClient.Response refused = importFile(admin, text, inMain());
            assertThat(refused.status()).isEqualTo(400);
            assertThat(problemsOf(refused)).hasSize(1);
        }
        assertThat(problemsOf(importFile(admin, " ".repeat(1_000_001) + EXAMPLE, inMain())))
                .singleElement()
                .asString()
                .startsWith("file size");
        assertThat(importFile(admin, "x".repeat(9_000_000), inMain()).status()).isEqualTo(400);
    }

    @Test
    void whenFileHasTooManyStages_thenItIsRefusedBeforeAnythingIsLookedUp() {
        List<String> stages = new ArrayList<>();
        IntStream.range(0, 201).forEach(number -> stages.add("{\"stageKey\": \"" + number + "\"}"));
        String file = "{\"formatVersion\": 1, \"name\": \"x\", \"contextPropagationEnabled\": true, \"stages\": ["
                + String.join(",", stages) + "], \"connectors\": []}";

        assertThat(problemsOf(importFile(admin, file, inMain())))
                .anySatisfy(text -> assertThat(text).startsWith("file.stages size must be"));
    }

    private static Map<String, Object> inMain() {
        return Map.of("projectId", MAIN);
    }

    private void createServices() {
        createService("booking-service");
        createService("payment-service");
    }

    private static FlowGraph graphOf(ApiClient.Response session) {
        return JSON.treeToValue(session.json().path("graph"), FlowGraph.class);
    }

    private static ApiClient.Response importFile(ApiClient person, String file, Map<String, Object> target) {
        Map<String, Object> request = new HashMap<>(target);
        request.put("file", file);
        return person.post(IMPORT, request);
    }

    private String export(ApiClient.Response version) {
        return admin.get("/api/v1/flows/" + version.json().path("flowId").asLong() + "/versions/"
                        + version.json().path("id").asLong() + "/file")
                .text();
    }

    private static List<String> namesIn(ApiClient.Response refused) {
        return refused.json()
                .path("services")
                .valueStream()
                .map(JsonNode::asString)
                .toList();
    }

    private static List<String> problemsOf(ApiClient.Response refused) {
        return refused.json()
                .path("errors")
                .valueStream()
                .map(error -> error.path("field").asString() + " "
                        + error.path("message").asString())
                .toList();
    }

    private static String readExample() {
        try (InputStream file = FlowImportTest.class.getResourceAsStream("/flow-file-example.json")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
