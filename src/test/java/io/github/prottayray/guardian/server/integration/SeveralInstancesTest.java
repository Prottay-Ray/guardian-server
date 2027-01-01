package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.github.prottayray.guardian.server.GuardianServerApplication;
import io.github.prottayray.guardian.server.service.AuditRetentionService;
import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.AgentProgram;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.IdentityProvider;
import io.github.prottayray.guardian.server.support.RequestsInOneMoment;
import io.github.prottayray.guardian.server.support.RunningInstance;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.github.prottayray.guardian.server.support.SsoIntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/*
 * Two servers with one PostgreSQL and one Redis. Every client sends each request to the one that it did not use last,
 * as behind a proxy without sticky sessions.
 */
@ExtendWith(OutputCaptureExtension.class)
class SeveralInstancesTest extends SsoIntegrationTest {

    private static final String EMERGENCY = "emergency@guardian.test";

    private static ConfigurableApplicationContext second;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcConnectionDetails database;

    @Autowired
    private Environment settings;

    @Autowired
    private AuditRetentionService retention;

    @Autowired
    private TransactionTemplate transaction;

    @BeforeEach
    void startSecond() {
        createEmergencyAccount();
        if (second == null) {
            second = new SpringApplicationBuilder(GuardianServerApplication.class)
                    .profiles("test")
                    .run(Stream.concat(
                                    Stream.of(
                                            "--server.port=0",
                                            "--springdoc.api-docs.enabled=false",
                                            "--spring.datasource.url=" + database.getJdbcUrl(),
                                            "--spring.datasource.username=" + database.getUsername(),
                                            "--spring.datasource.password=" + database.getPassword()),
                                    Stream.of(
                                                    "guardian.redis.host",
                                                    "guardian.redis.port",
                                                    "guardian.redis.username",
                                                    "guardian.redis.password",
                                                    "guardian.redis.ssl.certificate-authority",
                                                    "guardian.sso.enabled",
                                                    "guardian.sso.issuer",
                                                    "guardian.sso.client-id",
                                                    "guardian.sso.client-secret")
                                            .map(name -> "--" + name + "=" + settings.getRequiredProperty(name)))
                            .toArray(String[]::new));
        }
    }

    @AfterAll
    static void stopSecond() {
        if (second != null) {
            second.close();
            second = null;
        }
    }

    @Override
    protected ApiClient anonymous() {
        return second == null ? super.anonymous() : new ApiClient(port, portOfSecond());
    }

    @Test
    void whenFlowIsWrittenTriedAndPublished_thenEveryRequestCanGoElsewhere() {
        ApiClient admin = signIn(EMERGENCY);
        long serviceId = idOf(admin.post("/api/v1/services", Map.of("name", "booking")));
        admin.put("/api/v1/projects/" + MAIN + "/services/" + serviceId, null);
        String session = "/api/v1/editor-sessions/"
                + admin.post("/api/v1/editor-sessions", Map.of("name", "Booking", "projectId", MAIN))
                        .json()
                        .path("id")
                        .asString();

        ApiClient.Response changed =
                admin.put(session + "/graph", Map.of("editRevision", 0, "graph", BookingFlow.graph(serviceId)));
        ApiClient.Response tried = admin.post(
                session + "/try", Map.of("steps", List.of(Map.of("request", Map.of("method", "GET", "target", "/")))));
        ApiClient.Response version = admin.post(session + "/finalize", Map.of("editRevision", 1));
        ApiClient.Response setting = admin.post(
                "/api/v1/flows/" + version.json().path("flowId").asLong() + "/environments/" + DEVELOPMENT
                        + "/settings",
                Map.of("versionId", idOf(version), "enforcementMode", "MONITOR", "enabled", true));

        assertThat(List.of(changed.status(), tried.status(), version.status(), setting.status()))
                .as("%s %s %s %s", changed.text(), tried.text(), version.text(), setting.text())
                .containsExactly(200, 200, 200, 201);
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        ApiClient.Response first = sdk.pull(null);
        assertThat(first.json().toString()).contains("Booking");
        String snapshot = first.json().path("snapshotId").asString();
        assertThat(sdk.pull(null).json().path("snapshotId").asString()).isEqualTo(snapshot);
        assertThat(sdk.pullKnowing(snapshot).status()).isEqualTo(304);
        assertThat(sdk.pullKnowing(snapshot).status()).isEqualTo(304);
    }

    @Test
    void whenInstanceUsesBothServers_thenVersionStartsOnce() {
        ApiClient admin = signIn(EMERGENCY);
        long serviceId = idOf(admin.post("/api/v1/services", Map.of("name", "booking")));
        admin.put("/api/v1/projects/" + MAIN + "/services/" + serviceId, null);
        RunningInstance instance = new RunningInstance(new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT)));
        String session = "/api/v1/editor-sessions/"
                + admin.post("/api/v1/editor-sessions", Map.of("name", "Booking", "projectId", MAIN))
                        .json()
                        .path("id")
                        .asString();
        admin.put(session + "/graph", Map.of("editRevision", 0, "graph", BookingFlow.graph(serviceId)));
        ApiClient.Response version = admin.post(session + "/finalize", Map.of("editRevision", 1));
        String flow = "/api/v1/flows/" + version.json().path("flowId").asLong();
        admin.post(
                flow + "/environments/" + DEVELOPMENT + "/settings",
                Map.of("versionId", idOf(version), "enforcementMode", "MONITOR", "enabled", true));
        assertThat(instance.flow().path("publishedVersionId").isNull()).isTrue();

        instance.load();

        await().atMost(Duration.ofSeconds(20))
                .until(() -> !instance.flow().path("publishedVersionId").isNull());
        assertThat(admin.get("/api/v1/audit-events?action=VERSION_STARTED")
                        .json()
                        .path("items")
                        .size())
                .isEqualTo(1);
    }

    @Test
    void whenRequestOfSdkIsRepeatedElsewhere_thenItIsRefused() {
        ApiClient admin = signIn(EMERGENCY);
        long serviceId = idOf(admin.post("/api/v1/services", Map.of("name", "booking")));
        SdkClient sdk = new SdkClient(
                anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
        Map<String, String> headers = sdk.sign("GET", null, "", System.currentTimeMillis(), SdkClient.newNonce());

        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(200);
        assertThat(sdk.send("GET", null, null, headers).status()).isEqualTo(401);
    }

    @Test
    void whenPersonSignsOut_thenSessionEndsEverywhere() {
        ApiClient admin = signIn(EMERGENCY);
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(200);
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(200);

        admin.post("/api/v1/auth/logout", null);

        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(401);
        assertThat(admin.get("/api/v1/auth/me").status()).isEqualTo(401);
    }

    @Test
    void whenSomebodyTriesPasswords_thenServersCountTogether() {
        ApiClient visitor = anonymous();
        List<Integer> statuses = IntStream.range(0, 11)
                .mapToObj(attempt -> visitor.login(EMERGENCY, "wrong-password").status())
                .toList();

        assertThat(statuses.subList(0, 10)).containsOnly(401);
        assertThat(statuses.get(10)).isEqualTo(429);
    }

    @Test
    void whenPersonComesBackFromProviderElsewhere_thenTheyAreSignedIn() {
        String email = "asha-" + UUID.randomUUID() + "@guardian.test";
        createUser(email, "MEMBER");
        IdentityProvider.createPerson(email, true);

        ApiClient asha = signInWithSso(email);

        assertThat(asha.get("/api/v1/auth/me").json().path("email").asString()).isEqualTo(email);
        assertThat(asha.get("/api/v1/auth/me").status()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {AgentClient.CURRENT, AgentClient.EARLIER})
    void whenAgentCallsTools_thenEveryServerAnswers(String protocol) {
        ApiClient admin = signIn(EMERGENCY);
        String token = admin.post("/api/v1/agent-tokens", Map.of("name", "Claude Code"))
                .json()
                .path("secret")
                .asString();
        AgentClient agent = new AgentClient(anonymous(), token, protocol);

        for (int call = 0; call < 4; call++) {
            assertThat(agent.call("find_flows", Map.of()).failed()).isFalse();
        }
    }

    @Test
    void whenProgramSignsInWithTheBrowser_thenEveryRequestCanGoElsewhere() {
        ApiClient admin = signIn(EMERGENCY);
        AgentProgram program = new AgentProgram(anonymous());

        JsonNode tokens = program.connect(admin, Map.of());
        for (int renewal = 0; renewal < 3; renewal++) {
            tokens = program.refresh(tokens).json();
            assertThat(program.agent(tokens).call("find_flows", Map.of()).failed())
                    .isFalse();
        }
    }

    @Test
    void whenNightlyJobRunsOnBoth_thenItIsDoneAndRecordedOnce() {
        signIn(EMERGENCY);
        jdbc.sql("alter table audit_event disable trigger user").update();
        jdbc.sql("update audit_event set at = at - interval '366 days'").update();
        jdbc.sql("alter table audit_event enable trigger user").update();

        CompletableFuture.allOf(
                        CompletableFuture.runAsync(retention::removeOldEvents),
                        CompletableFuture.runAsync(second.getBean(AuditRetentionService.class)::removeOldEvents))
                .join();

        assertThat(jdbc.sql("select action from audit_event")
                        .query(String.class)
                        .list())
                .containsExactly("AUDIT_EVENTS_REMOVED");
    }

    // Both servers find the code unused.
    @Test
    void whenBothServersGetTheSameCodeOfAnAgent_thenThereIsOneToken() {
        ApiClient admin = signIn(EMERGENCY);
        AgentProgram program = new AgentProgram(anonymous());
        String code = program.getCode(admin, Map.of());

        List<ApiClient.Response> answers = new RequestsInOneMoment(jdbc, transaction)
                .send(
                        "lock table agent_token in exclusive mode",
                        () -> {},
                        List.of(() -> program.exchange(code), () -> program.exchange(code)));

        assertThat(answers).extracting(ApiClient.Response::status).containsExactlyInAnyOrder(200, 400);
        assertThat(jdbc.sql("select count(*) from agent_token")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void whenDocumentationIsOff_thenItIsNotFoundAndServerStartsWithoutWarnings(CapturedOutput output) {
        ApiClient admin = new ApiClient(portOfSecond());
        admin.login(EMERGENCY, PASSWORD);

        assertThat(admin.get("/v3/api-docs").status()).isEqualTo(404);
        assertThat(admin.get("/swagger-ui.html").status()).isEqualTo(404);
        assertThat(output.getAll()).doesNotContain("HmacRequestStateCodec");
    }

    // It asks PostgreSQL first and Redis afterwards, so Redis has to be there until the round ends.
    @Test
    void whenServerStopsWhileItLooksForVersions_thenItFinishesWithRedis(CapturedOutput output) {
        CompletableFuture<Void> stop = new CompletableFuture<>();

        transaction.executeWithoutResult(status -> {
            jdbc.sql("lock table flow_setting").update();
            // Both servers look every two seconds.
            await().atMost(Duration.ofSeconds(4)).until(() -> waitingForSettings() == 2);
            CompletableFuture.runAsync(SeveralInstancesTest::stopSecond)
                    .whenComplete((done, failure) -> stop.complete(done));
            // Long enough for Redis to be stopped too early.
            assertThatThrownBy(() -> stop.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        });

        stop.join();
        assertThat(output.getAll())
                .contains("Graceful shutdown complete")
                .doesNotContain("Could not look for versions");
    }

    private int waitingForSettings() {
        return jdbc.sql("select count(*) from pg_locks where relation = 'flow_setting'::regclass and not granted")
                .query(Integer.class)
                .single();
    }

    private static int portOfSecond() {
        return second.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
    }

    private static long idOf(ApiClient.Response response) {
        return response.json().path("id").asLong();
    }
}
