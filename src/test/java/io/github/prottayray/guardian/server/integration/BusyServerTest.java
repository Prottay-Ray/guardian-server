package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.service.ExpressionWorkService;
import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.convention.TestBean;
import tools.jackson.databind.JsonNode;

// The only slot for expensive work is taken by somebody else.
class BusyServerTest extends FlowIntegrationTest {

    private static final Caller SOMEBODY = new Caller(0, 0, false, null);

    private static final int CALLS_PER_PERSON = 4;
    private static final Map<String, Object> UNKNOWN_FIELD = Map.of("unknown", true);

    @TestBean
    private ExpressionWorkService expressionWork;

    @Autowired
    private ExpressionWorkService work;

    private final CountDownLatch finish = new CountDownLatch(1);
    private CompletableFuture<Void> expensive = CompletableFuture.completedFuture(null);
    private ApiClient.Response version;
    private long flowId;

    static ExpressionWorkService expressionWork() {
        return new ExpressionWorkService(1, Duration.ofMillis(50));
    }

    @BeforeEach
    void publishFlow() {
        version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        flowId = version.json().path("flowId").asLong();
        publish(version);
    }

    @AfterEach
    void finishWork() {
        finish.countDown();
        expensive.join();
    }

    @Test
    void whenServerIsBusy_thenExpensiveCallsAreRefusedUntilItIsNot() {
        String session = openNewFlow("Other");
        Map<String, Object> steps =
                Map.of("steps", List.of(Map.of("request", Map.of("method", "GET", "target", "/bookings"))));
        String tryVersion = "/api/v1/flows/" + flowId + "/versions/"
                + version.json().path("id").asLong() + "/try";

        makeBusy();
        ApiClient.Response refused = admin.post(tryVersion, steps);

        assertThat(refused.status()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After")).contains("2");
        assertThat(List.of(
                        refused,
                        admin.post(session(session) + "/try", steps),
                        admin.post(session(session) + "/validate", null),
                        finalizeVersion(session, 0),
                        publish(version, STAGING)))
                .extracting(ApiClient.Response::code)
                .containsOnly("SERVER_BUSY");

        finishWork();
        assertThat(admin.post(tryVersion, steps).status()).isEqualTo(200);
    }

    @Test
    void whenServerIsBusy_thenAgentIsToldToTryAgain() {
        AgentClient agent = agentOf(admin, Map.of());
        makeBusy();

        assertThat(agent.call("explain_flow", Map.of("flowId", flowId)).code()).isEqualTo("SERVER_BUSY");
        assertThat(agent.call("find_flows", Map.of()).failed()).isFalse();
    }

    @Test
    void whenServerIsBusy_thenFlowCanStillBeStoppedButNotStarted() {
        makeBusy();

        assertThat(change(flowId, developmentSetting(), Map.of("enforcementMode", "DISABLED"))
                        .status())
                .isEqualTo(200);
        switchOff(flowId);
        assertThat(change(flowId, developmentSetting(), Map.of("enabled", true)).code())
                .isEqualTo("SERVER_BUSY");
    }

    @Test
    void whenServerIsBusy_thenSdksAndPeopleSigningInDoNotWait() {
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        makeBusy();

        assertThat(versionIds(sdk.pull(null).json()))
                .containsExactly(version.json().path("id").asLong());
        assertThat(signedInAs("VIEWER").get("/api/v1/flows").status()).isEqualTo(200);
    }

    @Test
    void whenSomebodyHasTooManyCalls_thenTheNextIsRefusedBeforeItsBodyIsRead() {
        String url = session(openNewFlow("Other")) + "/try";
        Caller person =
                new Caller(admin.get("/api/v1/auth/me").json().path("id").asLong(), 0, true, null);
        IntStream.range(0, CALLS_PER_PERSON).forEach(call -> work.enter(person));

        ApiClient.Response refused = admin.post(url, UNKNOWN_FIELD);
        IntStream.range(0, CALLS_PER_PERSON).forEach(call -> work.leave(person));

        assertThat(refused.code()).isEqualTo("SERVER_BUSY");
        // A call that fails gives its place back.
        assertThat(IntStream.rangeClosed(0, CALLS_PER_PERSON).mapToObj(call -> admin.post(url, UNKNOWN_FIELD)))
                .extracting(ApiClient.Response::code)
                .containsOnly("INVALID_REQUEST");
    }

    private JsonNode developmentSetting() {
        return setting(flowId, DEVELOPMENT);
    }

    private void makeBusy() {
        CountDownLatch started = new CountDownLatch(1);
        expensive = CompletableFuture.runAsync(() -> work.run(SOMEBODY, () -> {
            started.countDown();
            await(finish);
            return null;
        }));
        await(started);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
