package io.github.prottayray.guardian.server.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.prottayray.guardian.server.support.ApiClient;
import io.github.prottayray.guardian.server.support.FlowIntegrationTest;
import io.github.prottayray.guardian.server.support.SdkClient;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

// Requests that wait for the database use all threads of the server, so the next ones have to wait for a thread.
class OverloadTest extends FlowIntegrationTest {

    private static final int THREADS = 50;
    private static final Duration UNTIL_ALL_ARRIVED = Duration.ofMillis(500);
    private static final Duration LONGER_THAN_SDK_MAY_WAIT = Duration.ofMillis(2_200);

    private final ExecutorService callers = Executors.newCachedThreadPool();

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient database;

    @Autowired
    private MeterRegistry meters;

    private SdkClient sdk;

    @BeforeEach
    void issueCredential() {
        sdk = new SdkClient(anonymous(), admin.post("/api/v1/services/" + serviceId + "/credentials", IN_DEVELOPMENT));
    }

    @AfterEach
    void stopCallers() {
        callers.shutdownNow();
    }

    @Test
    void whenSdkWaitedTooLong_thenItIsToldToAskAgainAndConsoleIsAnswered() {
        double before = overloads();
        CompletableFuture<ApiClient.Response> late = new CompletableFuture<>();
        CompletableFuture<ApiClient.Response> console = new CompletableFuture<>();
        List<CompletableFuture<ApiClient.Response>> first = transaction.execute(status -> {
            database.sql("lock table service in access exclusive mode").update();
            List<CompletableFuture<ApiClient.Response>> waiting =
                    IntStream.range(0, THREADS).mapToObj(number -> pull()).toList();
            pause(UNTIL_ALL_ARRIVED);
            pull().thenAccept(late::complete);
            CompletableFuture.supplyAsync(() -> anonymous().get("/api/v1/auth/csrf"), callers)
                    .thenAccept(console::complete);
            pause(LONGER_THAN_SDK_MAY_WAIT);
            return waiting;
        });

        assertThat(late.join().status()).isEqualTo(429);
        assertThat(late.join().code()).isEqualTo("SERVER_BUSY");
        assertThat(late.join().headers().firstValue("Retry-After")).contains("2");
        assertThat(console.join().status()).isLessThan(300);
        // Some of them can wait too long for a connection to the database, which is another reason to be refused.
        first.forEach(CompletableFuture::join);
        assertThat(overloads()).isGreaterThan(before);
        assertThat(sdk.pull(null).status()).isEqualTo(200);
    }

    private CompletableFuture<ApiClient.Response> pull() {
        return CompletableFuture.supplyAsync(() -> sdk.pull(null), callers);
    }

    private double overloads() {
        return meters.get("guardian.sdk.overload").counter().count();
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
