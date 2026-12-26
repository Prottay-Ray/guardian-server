package io.github.prottayray.guardian.server.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class AgentClientDocumentServiceTest {

    private static final String VALID = "{\"client_id\":\"x\",\"client_name\":\"Claude\",\"logo_uri\":\"y\"}";

    private final AgentClientDocumentService documents =
            new AgentClientDocumentService(JsonMapper.builder().build());
    private final CountDownLatch finished = new CountDownLatch(1);
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(threads);
        server.start();
        answer("/target", 200, VALID);
    }

    @AfterEach
    void stop() {
        finished.countDown();
        server.stop(0);
        threads.shutdownNow();
    }

    @Test
    void whenDescriptionIsValid_thenItIsRead() {
        assertThat(documents.read(address("/target")).clientName()).isEqualTo("Claude");
    }

    @ParameterizedTest
    @CsvSource({"404, {}", "302, {}", "200, null", "200, <html>", "200, ''", "200, LONG"})
    void whenAnswerIsNotDescription_thenProgramIsRefused(int status, String body) {
        answer("/client", status, "LONG".equals(body) ? "{\"a\":\"" + "x".repeat(20_000) + "\"}" : body);

        assertUnreadable("/client");
    }

    @Test
    void whenNobodyAnswers_thenProgramIsRefused() {
        int port = server.getAddress().getPort();
        server.stop(0);

        assertThatThrownBy(() -> documents.read(URI.create("http://127.0.0.1:" + port + "/client")))
                .isInstanceOf(AgentSignInException.class);
    }

    @Test
    void whenAnswerNeverEnds_thenServerStopsWaiting() {
        server.createContext("/slow", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            await();
        });
        Instant start = Instant.now();

        assertUnreadable("/slow");

        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(9));
    }

    private void assertUnreadable(String path) {
        assertThatThrownBy(() -> documents.read(address(path)))
                .isInstanceOfSatisfying(
                        AgentSignInException.class,
                        refused -> assertThat(refused.getProblem()).isEqualTo(AgentSignInProblem.CLIENT_UNREADABLE));
    }

    private void answer(String path, int status, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Location", "/target");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private void await() {
        try {
            finished.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private URI address(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }
}
