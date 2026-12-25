package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.AgentClient;
import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.BookingFlow;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

@ExtendWith(OutputCaptureExtension.class)
class OutageTest extends FlowIntegrationTest {

    @Autowired
    @Qualifier("redis") private GenericContainer<?> redisContainer;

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

        List<ApiClient.Response> responses = withoutRedis(() -> List.of(
                admin.get("/api/v1/flows"),
                admin.post(session(session) + "/validate", null),
                visitor.login("admin@guardian.test", PASSWORD),
                sdk.pull(null),
                agent.send("tools/list", Map.of(), Map.of())));

        assertThat(responses).allSatisfy(response -> {
            assertThat(response.status()).isEqualTo(503);
            assertThat(response.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");
            assertThat(response.headers().firstValue("X-Request-ID")).isPresent();
        });
        String logged = output.getAll().substring(before);
        assertThat(logged).doesNotContain("\tat ");
        assertThat(logged.lines().filter(line -> line.contains(" ERROR ")))
                .hasSizeGreaterThanOrEqualTo(responses.size())
                .allMatch(line -> line.contains("A required data store is unavailable. "));
    }

    @Test
    void whenProbeFails_thenItIsOneLineInTheLog(CapturedOutput output) {
        ApiClient platform = anonymous();

        int status =
                withoutRedis(() -> platform.get("/actuator/health/readiness").status());

        assertThat(status).isEqualTo(503);
        assertThat(output)
                .contains(" INFO ", "GET /actuator/health/readiness -> 503")
                .doesNotContain("\tat ");
    }

    private <T> T withoutRedis(Supplier<T> calls) {
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(redisContainer.getContainerId()).exec();
        try {
            return calls.get();
        } finally {
            docker.unpauseContainerCmd(redisContainer.getContainerId()).exec();
        }
    }
}
