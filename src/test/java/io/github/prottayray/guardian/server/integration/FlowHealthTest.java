package io.github.prottayray.guardian.server.integration;

import static io.github.prottayray.guardian.server.support.BookingFlow.CREATE;
import static io.github.prottayray.guardian.server.support.BookingFlow.INITIATE;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.IdentifierSpec;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.responsedto.FlowListItemResponse;
import io.github.prottayray.guardian.server.service.FlowListService;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.Outage;
import io.github.prottayray.guardian.server.support.RedisServer;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

// What the list of flows says about how they work. The page of a flow has to say the same.
@ExtendWith(OutputCaptureExtension.class)
class FlowHealthTest extends FlowIntegrationTest {

    private static final String FLOWS = "/api/v1/flows";
    private static final String WORKS =
            "\"serverSideStorage\":\"REDIS\",\"versions\":[{\"flowVersionId\":\"%s\",\"problem\":null";
    private static final String HAS_NO_STORAGE = WORKS.replace("\"REDIS\"", "null");
    private static final String RULE_UNKNOWN = WORKS.replace("\"problem\":null", "\"problem\":\"RULE_UNKNOWN\"");

    @Autowired
    private FlowListService flowList;

    private ApiClient.Response version;
    private long flowId;
    private ApiClient.Response credential;

    @BeforeEach
    void publishFlow() {
        version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = version.json().path("flowId").asLong();
        publish(version);
        credential = admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT);
    }

    @Test
    void whenNoInstanceIsConnected_thenServiceIsMissing() {
        JsonNode health = health(DEVELOPMENT);

        assertThat(health.path("missingServices").toString()).isEqualTo("{\"count\":1,\"names\":[\"booking\"]}");
        assertThat(health.path("problems").isEmpty()).isTrue();
        assertThat(health.path("silentInstances").asInt()).isZero();
        assertThat(health.path("stages").asInt()).isEqualTo(5);
        assertThat(health.path("stagesWithoutRequest").toString())
                .isEqualTo("{\"count\":5,\"names\":[\"Create booking\",\"Initiate payment\",\"Process payment\"]}");
        assertSameAsRollout();
    }

    @Test
    void whenInstanceDoesNotReport_thenNothingIsKnownAboutIt() {
        connect();

        JsonNode health = health(DEVELOPMENT);

        assertThat(health.path("missingServices").path("count").asInt()).isZero();
        assertThat(health.path("silentInstances").asInt()).isEqualTo(1);
        assertSameAsRollout();
    }

    @Test
    void whenStagesDoNotWork_thenEachCountsOnce() {
        report(connect(), version, HAS_NO_STORAGE, List.of(CREATE, INITIATE), List.of(CREATE));

        JsonNode health = health(DEVELOPMENT);

        assertThat(health.path("problems").toString())
                .isEqualTo("[{\"code\":\"SERVER_STORAGE_MISSING\",\"stages\":4,\"instances\":1},"
                        + "{\"code\":\"STAGE_UNHANDLED\",\"stages\":2,\"instances\":1}]");
        assertThat(health.path("failingStages").path("count").asInt()).isEqualTo(5);
        assertThat(health.path("failingServices").path("count").asInt()).isZero();
        assertThat(health.path("stagesWithoutRequest").path("count").asInt()).isEqualTo(4);
        assertSameAsRollout();
    }

    @Test
    void whenVersionCannotBeUsed_thenServiceIsNamed() {
        report(connect(), version, RULE_UNKNOWN, List.of(), List.of());

        JsonNode health = health(DEVELOPMENT);

        assertThat(health.path("problems").toString())
                .isEqualTo("[{\"code\":\"RULE_UNKNOWN\",\"stages\":0,\"instances\":1}]");
        assertThat(health.path("failingServices").toString()).isEqualTo("{\"count\":1,\"names\":[\"booking\"]}");
        assertThat(health.path("failingStages").path("count").asInt()).isZero();
        assertSameAsRollout();
    }

    @Test
    void whenVersionWaits_thenItsProblemsAreKnownButRefuseNothing() {
        SdkClient sdk = connect();
        report(sdk, version, WORKS, List.of(CREATE), List.of());
        change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        ApiClient.Response next = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        change(
                flowId,
                setting(flowId, DEVELOPMENT),
                Map.of("versionId", next.json().path("id").asLong()));
        report(sdk, next, RULE_UNKNOWN + ",\"usesOlderVersion\":false", List.of(), List.of());

        JsonNode health = health(DEVELOPMENT);

        assertThat(setting(flowId, DEVELOPMENT).path("start").path("state").asString())
                .isEqualTo("WAITING");
        assertThat(health.path("problems").toString())
                .isEqualTo("[{\"code\":\"RULE_UNKNOWN\",\"stages\":0,\"instances\":1}]");
        assertThat(olderVersion()).isEqualTo("null");
        assertSameAsRollout();
    }

    // Requests are only refused in ENFORCE, so MONITOR says nothing. The answers come from two audiences.
    @Test
    void whenEnforcedVersionCannotBeUsed_thenTheWorstInstanceCounts() {
        publish(version, DEVELOPMENT, "team-a");
        SdkClient first = connect();
        SdkClient second = new SdkClient(anonymous(), credential, "team-a").as("instance-2");
        report(first, version, RULE_UNKNOWN + ",\"usesOlderVersion\":true", List.of(), List.of());
        report(second, version, RULE_UNKNOWN + ",\"usesOlderVersion\":false", List.of(), List.of());
        assertThat(olderVersion()).isEqualTo("null");

        change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));
        assertThat(olderVersion()).isEqualTo("true");

        change(flowId, setting(flowId, DEVELOPMENT, "team-a"), Map.of("enforcementMode", "ENFORCE"));
        assertThat(olderVersion()).isEqualTo("false");

        report(second, version, RULE_UNKNOWN, List.of(), List.of());
        assertThat(olderVersion()).isEqualTo("null");

        report(first, version, WORKS, List.of(), List.of());
        report(second, version, WORKS, List.of(), List.of());
        assertThat(olderVersion()).isEqualTo("null");
    }

    private String olderVersion() {
        JsonNode answer = health(DEVELOPMENT).path("usesOlderVersion");
        assertThat(answer.isMissingNode()).isFalse();
        return answer.toString();
    }

    @Test
    void whenServiceOnlyMonitorsEnforcedFlow_thenItIsNamedButDoesNotFail() {
        String monitored = WORKS + ",\"monitoredByService\":true";
        report(connect(), version, monitored, List.of(), List.of());
        assertThat(health(DEVELOPMENT).path("problems").isEmpty()).isTrue();

        change(flowId, setting(flowId, DEVELOPMENT), Map.of("enforcementMode", "ENFORCE"));

        JsonNode health = health(DEVELOPMENT);
        assertThat(health.path("problems").toString())
                .isEqualTo("[{\"code\":\"MONITORED_BY_SERVICE\",\"stages\":0,\"instances\":1}]");
        assertThat(health.path("monitoringServices").toString()).isEqualTo("{\"count\":1,\"names\":[\"booking\"]}");
        assertThat(health.path("failingServices").path("count").asInt()).isZero();
        assertSameAsRollout();
    }

    @Test
    void whenAudienceHasItsOwnVersion_thenBothSettingsCountTogether() {
        ApiClient.Response next = finalizeNextVersion(flowId, BookingFlow.graph(serviceId));
        publish(next, DEVELOPMENT, "team-a");
        report(connect(), version, WORKS, List.of(CREATE), List.of());
        report(
                new SdkClient(anonymous(), credential, "team-a").as("instance-2"),
                next,
                WORKS,
                List.of(CREATE, INITIATE),
                List.of());

        JsonNode health = health(DEVELOPMENT);

        assertThat(health.path("problems").toString())
                .isEqualTo("[{\"code\":\"STAGE_UNHANDLED\",\"stages\":2,\"instances\":2}]");
        assertThat(health.path("stages").asInt()).isEqualTo(5);
        assertSameAsRollout();
    }

    // One of the audiences never sends the request that its version is about.
    @Test
    void whenOneVersionOfStageHasHadNoRequest_thenStageCountsAsUnused() {
        FlowGraph changed = BookingFlow.withStage(
                BookingFlow.graph(serviceId),
                CREATE,
                stage -> BookingFlow.withIdentifier(
                        stage,
                        new IdentifierSpec("request.path == '/orders'", ResolutionPolicy.INITIALIZE, null, null)));
        publish(finalizeNextVersion(flowId, changed), DEVELOPMENT, "team-a");
        report(connect(), version, WORKS, List.of(), List.of(CREATE, INITIATE));

        JsonNode unused = health(DEVELOPMENT).path("stagesWithoutRequest");

        assertThat(unused.path("count").asInt()).isEqualTo(4);
        assertThat(unused.path("names").toString()).doesNotContain("Initiate payment");
        assertSameAsRollout();
    }

    @Test
    void whenFlowRunsInSeveralEnvironments_thenEachHasItsOwnEntry() {
        publish(version, STAGING);
        report(connect(), version, WORKS, List.of(), List.of(CREATE));

        assertThat(health(DEVELOPMENT).path("missingServices").path("count").asInt())
                .isZero();
        assertThat(health(STAGING).path("missingServices").path("count").asInt())
                .isEqualTo(1);
        assertThat(health(STAGING).path("stagesWithoutRequest").path("count").asInt())
                .isEqualTo(5);

        switchOff(flowId);
        assertThat(health(DEVELOPMENT)).isNull();
        assertThat(health(STAGING)).isNotNull();
    }

    @Test
    void whenPersonSeesOnlyOneFlow_thenListSaysNothingAboutOthers() {
        long hidden = createService("hidden-service");
        publish(finalizeNewFlow("Hidden", BookingFlow.graph(hidden)));
        long userId = createUser("guest@guardian.test", "MEMBER");
        jdbc.sql("insert into flow_member (flow_id, user_id, access_level) values (?, ?, 'VIEWER')")
                .params(flowId, userId)
                .update();

        ApiClient.Response list = signIn("guest@guardian.test").get(FLOWS);

        assertThat(list.json().path("items")).hasSize(1);
        assertThat(list.json().toString()).contains("\"health\":[{").doesNotContain("hidden-service");
    }

    // The session of a person is in Redis too, so this is about an outage that begins after it was read.
    @Test
    void whenRedisDoesNotAnswer_thenListWorksAndNothingIsKnown(CapturedOutput output) {
        Caller caller = new Caller(1, 1, true);
        FlowSearchRequest everything =
                new FlowSearchRequest(null, null, null, null, null, null, null, null, null, null);
        CursorPageRequest firstPage = new CursorPageRequest(null, null);
        assertThat(flowList.list(everything, firstPage, caller).items())
                .singleElement()
                .satisfies(flow -> assertThat(flow.health()).hasSize(1));

        List<FlowListItemResponse> flows = Outage.of(
                RedisServer.container(),
                () -> flowList.list(everything, firstPage, caller).items());

        assertThat(flows).singleElement().satisfies(flow -> {
            assertThat(flow.name()).isEqualTo("Booking");
            assertThat(flow.settings()).hasSize(1);
            assertThat(flow.health()).isNull();
        });
        assertThat(output)
                .contains("Answered without saying what works in the instances. ")
                .doesNotContain("\tat ");
    }

    private JsonNode health(long environmentId) {
        for (JsonNode entry : admin.get(FLOWS).json().path("items").get(0).path("health")) {
            if (entry.path("environmentId").asLong() == environmentId) {
                return entry;
            }
        }
        return null;
    }

    private void assertSameAsRollout() {
        JsonNode health = health(DEVELOPMENT);
        JsonNode rollout = admin.get(FLOWS + "/" + flowId + "/environments/" + DEVELOPMENT + "/rollout")
                .json();
        List<JsonNode> services = list(rollout.path("items"));
        List<JsonNode> problems = services.stream()
                .flatMap(service -> list(service.path("problems")).stream())
                .toList();
        assertThat(list(health.path("problems")).stream().map(problem -> problem.path("code")))
                .containsExactlyInAnyOrderElementsOf(
                        problems.stream().map(problem -> problem.path("code")).collect(Collectors.toSet()));
        assertThat(health.path("silentInstances").asInt())
                .isEqualTo(services.stream()
                        .mapToInt(service -> service.path("connectedInstances").asInt()
                                - service.path("reportingInstances").asInt())
                        .sum());
        assertSameCounts(services, problems, list(rollout.path("stages")));
    }

    private void assertSameCounts(List<JsonNode> services, List<JsonNode> problems, List<JsonNode> stages) {
        assertCount(
                "failingStages",
                problems,
                "stageKey",
                problem -> !problem.path("stageKey").isNull());
        assertCount(
                "failingServices",
                services,
                "serviceId",
                service -> list(service.path("problems")).stream()
                        .anyMatch(problem -> problem.path("stageKey").isNull() && !isMonitoring(problem)));
        assertCount(
                "monitoringServices",
                services,
                "serviceId",
                service -> list(service.path("problems")).stream().anyMatch(FlowHealthTest::isMonitoring));
        assertCount(
                "missingServices",
                services,
                "serviceId",
                service -> service.path("connectedInstances").asInt() == 0);
        assertCount(
                "stagesWithoutRequest",
                stages,
                "stageKey",
                stage -> stage.path("lastRequestAt").isNull());
    }

    private void assertCount(String field, List<JsonNode> found, String id, Predicate<JsonNode> isMeant) {
        assertThat(health(DEVELOPMENT).path(field).path("count").asLong())
                .as(field)
                .isEqualTo(found.stream()
                        .filter(isMeant)
                        .map(item -> item.path(id))
                        .distinct()
                        .count());
    }

    private static boolean isMonitoring(JsonNode problem) {
        return problem.path("code").asString().equals("MONITORED_BY_SERVICE");
    }

    private static List<JsonNode> list(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }

    private SdkClient connect() {
        SdkClient client = new SdkClient(anonymous(), credential);
        client.pull(null);
        return client;
    }

    private static void report(
            SdkClient sdk, ApiClient.Response version, String about, List<UUID> unhandled, List<UUID> matched) {
        sdk.pull(null);
        String body = "{%s,\"unhandledStageKeys\":%s,\"matchedStageKeys\":%s}]}"
                .formatted(about.formatted(randomId(version)), keys(unhandled), keys(matched));
        assertThat(sdk.report(body).status()).isEqualTo(204);
    }

    private static String keys(List<UUID> keys) {
        return keys.stream().map(key -> "\"" + key + "\"").toList().toString();
    }
}
