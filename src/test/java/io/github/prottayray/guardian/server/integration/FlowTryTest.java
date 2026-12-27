package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ValidatorSpec;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class FlowTryTest extends FlowIntegrationTest {

    private static final int TRIES_PER_PERSON = 900;

    @Test
    void whenWorkingCopyIsTried_thenAnswerIsAboutItsRevision() {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));

        ApiClient.Response result = admin.post(session(session) + "/try", steps(booking("private")));

        assertThat(result.status()).as(result.json().toString()).isEqualTo(200);
        assertThat(result.json().path("editRevision").asLong()).isEqualTo(1);
        JsonNode step = result.json().path("steps").get(0);
        assertThat(step.path("outcome").asString()).isEqualTo("DONE");
        assertThat(step.path("stageKey").asString()).isEqualTo(BookingFlow.CREATE.toString());
        assertThat(step.path("runAfter").path("expiresAfterMs").asLong()).isEqualTo(300_000);
        assertThat(admin.get(session(session)).json().path("editRevision").asLong())
                .isEqualTo(1);
    }

    @Test
    void whenStageFindsRunByValue_thenAnswerShowsTheSearch() {
        Map<String, Object> pay = Map.of(
                "request", Map.of("method", "POST", "target", "/payments"),
                "stores", Map.of("bookingId", "b1", "userId", 7));
        Map<String, Object> process = Map.of("sendsCookie", false, "request", processRequest());

        JsonNode steps = admin.post(versionUrl(BookingFlow.graph(serviceId)), steps(booking("x"), pay, process))
                .json()
                .path("steps");

        assertThat(steps.path(1).path("lookup").isNull()).isTrue();
        JsonNode found = steps.path(2);
        assertThat(found.path("outcome").asString()).as(steps.toString()).isEqualTo("DONE");
        assertThat(found.path("lookup").path("result").asString()).isEqualTo("FOUND");
        assertThat(found.path("lookup")
                        .path("searches")
                        .path(0)
                        .path("values")
                        .path("groups")
                        .toString())
                .isEqualTo("[{\"name\":\"booking_user\",\"values\":[\"b1\",7]}]");
    }

    private static Map<String, Object> processRequest() {
        return Map.of(
                "method", "POST",
                "target", "/payments/process",
                "headers", List.of(Map.of("name", "Content-Type", "value", "application/json")),
                "body", "{\"bookingId\": \"b1\", \"userId\": 7}");
    }

    @Test
    void whenFieldInsideOfListIsMisspelled_thenAnswerNamesItsPlace() {
        Map<String, Object> step = Map.of(
                "request", Map.of("method", "POST", "target", "/bookings"), "response", Map.of("statusCode", 402));

        ApiClient.Response refused = admin.post(versionUrl(BookingFlow.graph(serviceId)), steps(booking("x"), step));

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json().path("errors").path(0).path("field").asString())
                .isEqualTo("steps[1].response.statusCode");
    }

    @Test
    void whenSessionBelongsToAnotherPerson_thenItCannotBeTried() {
        String session = openNewFlow("Booking");

        assertThat(signedInAs("EDITOR")
                        .post(session(session) + "/try", steps(booking("x")))
                        .status())
                .isEqualTo(404);
    }

    @Test
    void whenViewerTriesVersion_thenNothingChanges() {
        String url = versionUrl(BookingFlow.graph(serviceId));
        ApiClient viewer = signedInAs("VIEWER");
        long events = count("audit_event");

        ApiClient.Response result = viewer.post(
                url, steps(booking("x"), Map.of("request", Map.of("method", "POST", "target", "/unknown"))));

        assertThat(result.status()).as(result.json().toString()).isEqualTo(200);
        assertThat(result.json().path("editRevision").isNull()).isTrue();
        assertThat(result.json().path("steps").get(1).path("outcome").asString())
                .isEqualTo("NO_STAGE");
        assertThat(count("audit_event")).isEqualTo(events);
    }

    // The log has the level DEBUG in tests.
    @Test
    void whenRequestsAreTried_thenTheirValuesAreNotLogged(CapturedOutput output) {
        String url = versionUrl(BookingFlow.graph(serviceId));
        String secret = "private-value";

        assertThat(admin.post(url, steps(booking(secret))).status()).isEqualTo(200);
        Map<String, Object> refused = Map.of(
                "request", Map.of("method", secret, "target", secret, "body", secret),
                "stores", Map.of("id", Collections.singletonList(null), secret, secret));
        ApiClient.Response problem = admin.post(url, steps(refused));
        Map<String, Object> unusable = Map.of(
                "request", Map.of("method", "POST", "target", "/bookings"),
                "stores", Map.of("list", Collections.singletonList(null), "other", secret));

        assertThat(problem.status()).isEqualTo(400);
        assertThat(problem.json().toString()).doesNotContain(secret);
        assertThat(admin.post(url, steps(unusable)).status()).isEqualTo(400);
        assertThat(output).contains("Trying 1 steps").doesNotContain(secret);
    }

    @Test
    void whenLimitsAreExceeded_thenCallIsRefused() {
        String url = versionUrl(BookingFlow.graph(serviceId));

        assertThat(admin.post(url, Map.of("steps", Collections.nCopies(21, booking("x"))))
                        .status())
                .isEqualTo(400);
        assertThat(admin.post(url, steps(booking("x".repeat(65_537)))).status()).isEqualTo(400);
        assertThat(admin.post(url, Map.of("steps", List.of())).status()).isEqualTo(400);
        // Time never goes back, so no step is before the one that was done last.
        Map<String, Object> earlier =
                Map.of("afterMs", -1, "request", booking("{}").get("request"));
        assertThat(admin.post(url, steps(earlier)).status()).isEqualTo(400);
    }

    @Test
    void whenExpressionNeedsTooMuchWork_thenAnswerNamesStage() {
        String check = "request.body.text.matches('[a-z]{400}x')";
        FlowGraph graph = BookingFlow.withStage(
                BookingFlow.graph(serviceId),
                BookingFlow.CREATE,
                stage -> BookingFlow.withValidator(stage, new ValidatorSpec(null, null, null, 1, check, null)));
        Map<String, Object> step = booking("{\"text\": \"" + "a".repeat(10_000) + "\"}");

        ApiClient.Response result = admin.post(versionUrl(graph), Map.of("steps", Collections.nCopies(10, step)));

        assertThat(result.status()).isEqualTo(422);
        assertThat(result.code()).isEqualTo("TOO_MUCH_WORK");
        assertThat(result.json().path("stageKey").asString()).isEqualTo(BookingFlow.CREATE.toString());
    }

    @Test
    void whenPersonTriesTooOften_thenOnlyThisPersonHasToWait() {
        String url = versionUrl(BookingFlow.graph(serviceId));
        ApiClient viewer = signedInAs("VIEWER");
        viewer.post(url, steps(booking("x")));
        String key = redis.keys("*try-flow*").iterator().next();
        redis.opsForValue().increment(key, TRIES_PER_PERSON);

        assertThat(viewer.post(url, steps(booking("x"))).code()).isEqualTo("RATE_LIMITED");
        assertThat(admin.post(url, steps(booking("x"))).status()).isEqualTo(200);
    }

    private String versionUrl(FlowGraph graph) {
        JsonNode version = finalizeNewFlow("Booking", graph).json();
        return "/api/v1/flows/" + version.path("flowId").asLong() + "/versions/"
                + version.path("id").asLong() + "/try";
    }

    private static Map<String, Object> steps(Object... steps) {
        return Map.of("steps", List.of(steps));
    }

    private static Map<String, Object> booking(String body) {
        return Map.of(
                "request",
                Map.of(
                        "method",
                        "POST",
                        "target",
                        "/bookings?token=private-value",
                        "headers",
                        List.of(Map.of("name", "Content-Type", "value", "application/json")),
                        "body",
                        body),
                "stores",
                Map.of("userId", "private-value"));
    }
}
