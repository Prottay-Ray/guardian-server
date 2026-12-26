package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.Outage;
import io.github.prottayray.guardian.server.support.RedisServer;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.EOFException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ExtendWith(OutputCaptureExtension.class)
class OutageTest extends FlowIntegrationTest {

    private static final int ROUNDS = 4;

    @Autowired
    private MeterRegistry meters;

    @Autowired
    private PostgreSQLContainer postgresContainer;

    @Autowired
    @Qualifier("handlerExceptionResolver") private HandlerExceptionResolver exceptionResolver;

    // Each request waits for the timeout of Redis, so one test tries all kinds of them.
    @Test
    void whenRedisDoesNotAnswer_thenEveryRequestGets503AndOneLineInTheLog(CapturedOutput output) {
        String session = openNewFlow("Booking");
        putGraph(session, 0, BookingFlow.graph(serviceId));
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        AgentClient agent = agentOf(admin, Map.of());
        ApiClient visitor = anonymous();
        int before = output.getAll().length();

        List<ApiClient.Response> responses = Outage.of(
                RedisServer.container(),
                () -> List.of(
                        admin.get("/api/v1/flows"),
                        admin.post(session(session) + "/validate", null),
                        visitor.login("admin@guardian.test", PASSWORD),
                        sdk.report("{\"versions\":[]}"),
                        agent.send("tools/list", Map.of(), Map.of()),
                        visitor.get("/mcp/oauth/authorize"),
                        visitor.post("/mcp/oauth/token", Map.of())));

        assertThat(responses).allSatisfy(response -> {
            assertThat(response.status()).isEqualTo(503);
            assertThat(response.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");
            assertThat(response.headers().firstValue("X-Request-ID")).isPresent();
        });
        String logged = output.getAll().substring(before);
        assertThat(logged).doesNotContain("\tat ");
        assertThat(logged).containsOnlyOnce("Redis does not work. ");
        // The report of the SDK is refused without a line of its own, because the first line says it for all.
        assertThat(logged.lines().filter(line -> line.contains(" ERROR ") && !line.contains("RedisOutageService")))
                .hasSizeGreaterThanOrEqualTo(responses.size() - 1)
                .allMatch(line -> line.contains("A required data store is unavailable. "));
    }

    @Test
    void whenProbeFails_thenItIsOneLineInTheLog(CapturedOutput output) {
        ApiClient platform = anonymous();

        int status = Outage.of(
                postgresContainer,
                () -> platform.get("/actuator/health/readiness").status());

        assertThat(status).isEqualTo(503);
        assertThat(output)
                .contains(" INFO ", "GET /actuator/health/readiness -> 503")
                .doesNotContain("\tat ");
    }

    // A new instance of an application has to start, although the server cannot check whether a request is repeated.
    @Test
    void whenRedisDoesNotAnswer_thenSdkGetsItsFlowsAndOnlyTheFirstRequestWaits(CapturedOutput output) {
        ApiClient.Response version = finalizeNewFlow("Booking", BookingFlow.graph(serviceId));
        publish(version);
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        sdk.pull(null);
        ApiClient platform = anonymous();
        double before = answeredWithoutRedis();

        Outage.of(RedisServer.container(), () -> {
            assertThat(timed(() -> assertDelivered(sdk.pull(null), "Booking"))).isLessThan(Duration.ofMillis(3_500));
            Map<String, String> signed = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
            assertThat(timed(() -> askOften(sdk, signed, version))).isLessThan(Duration.ofMillis(2_500));
            signed.put("X-Signature", "wrong");
            assertThat(sdk.send("GET", null, null, signed).status()).isEqualTo(401);
            assertThat(platform.get("/actuator/health/readiness").status()).isEqualTo(200);
            return null;
        });

        assertThat(answeredWithoutRedis()).isEqualTo(before + 22);
        assertThat(output.getAll().lines().filter(line -> line.contains(" ERROR ")))
                .singleElement()
                .asString()
                .contains("Redis does not work. ");
        waitForRedis();
        assertThat(output).contains("Redis works again after ").doesNotContain("\tat ");
        assertNonceIsChecked(sdk);
    }

    // More calls than the pool has connections, and the first ones use connections that nobody checks before.
    @Test
    void whenPostgresDoesNotAnswer_thenEveryRequestGets503WithinSecondsAndWorksAgainAfterwards(CapturedOutput output) {
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        ApiClient platform = anonymous();
        AgentProgram program = new AgentProgram(anonymous());
        List<Supplier<ApiClient.Response>> calls = List.of(
                () -> program.revoke("guardian_agent_x"),
                () -> admin.get("/api/v1/flows"),
                () -> admin.get("/api/v1/auth/me"),
                () -> anonymous().login("admin@guardian.test", PASSWORD),
                () -> sdk.pull(null),
                () -> platform.get("/actuator/health/readiness"));

        Instant start = Instant.now();
        List<Integer> statuses = Outage.of(postgresContainer, () -> atOnce(calls));

        assertThat(statuses).hasSize(calls.size() * ROUNDS).containsOnly(503);
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(12));
        assertThat(output).doesNotContain("\tat ", "Failed to validate connection");
        assertThat(atOnce(calls)).containsOnly(200, 204);
    }

    @Test
    void whenNobodyCanCheckPasswords_thenAttemptsDoNotCount() {
        ApiClient visitor = anonymous();
        redis.delete(redis.keys("AUTH:RATE:login:*"));

        int status = Outage.of(
                postgresContainer,
                () -> visitor.login("admin@guardian.test", PASSWORD).status());

        assertThat(status).isEqualTo(503);
        // For the address, the account, and both together.
        assertThat(redis.keys("AUTH:RATE:login:*")).hasSize(3).allSatisfy(key -> {
            assertThat(redis.opsForValue().get(key)).isEqualTo("0");
            assertThat(redis.getExpire(key)).isPositive();
        });
    }

    @Test
    void whenPostgresClosesConnection_thenSpringDoesNotTakeItForTheClient() {
        var failure = new CannotCreateTransactionException(
                "Could not open JPA EntityManager", new SQLException("I/O error", "08006", new EOFException()));

        assertThatThrownBy(() -> exceptionResolver.resolveException(
                        new MockHttpServletRequest(), new MockHttpServletResponse(), new Object(), failure))
                .isSameAs(failure);
    }

    private static void assertDelivered(ApiClient.Response response, String content) {
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.text()).contains(content);
    }

    private static Duration timed(Runnable calls) {
        Instant start = Instant.now();
        calls.run();
        return Duration.between(start, Instant.now());
    }

    private double answeredWithoutRedis() {
        return meters.get("guardian.sdk.without.redis").counter().count();
    }

    private static List<Integer> atOnce(List<Supplier<ApiClient.Response>> calls) {
        ExecutorService threads = Executors.newFixedThreadPool(calls.size() * ROUNDS);
        try {
            List<CompletableFuture<Integer>> answers = Collections.nCopies(ROUNDS, calls).stream()
                    .flatMap(List::stream)
                    .map(call -> CompletableFuture.supplyAsync(() -> call.get().status(), threads))
                    .toList();
            return answers.stream().map(CompletableFuture::join).toList();
        } finally {
            threads.shutdown();
        }
    }

    private static void askOften(SdkClient sdk, Map<String, String> signed, ApiClient.Response version) {
        for (int request = 0; request < 20; request++) {
            assertDelivered(sdk.send("GET", null, null, signed), "Booking");
        }
        assertDelivered(sdk.load(randomId(version)), "Create booking");
        assertThat(sdk.report("{\"versions\":[]}").status()).isEqualTo(503);
    }

    private static void assertNonceIsChecked(SdkClient sdk) {
        Map<String, String> signed = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());
        assertThat(sdk.send("GET", null, null, signed).status()).isEqualTo(200);
        assertThat(sdk.send("GET", null, null, signed).status()).isEqualTo(401);
    }
}
