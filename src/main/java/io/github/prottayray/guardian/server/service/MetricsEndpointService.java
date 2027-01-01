package io.github.prottayray.guardian.server.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.prottayray.guardian.server.properties.MetricsProperties;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/*
 * Serves the metrics on a port of their own, and nothing else there. So whoever publishes the port of the API does not
 * publish the metrics, and whoever may read the metrics does not reach the API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MetricsEndpointService implements SmartLifecycle {

    private static final String PATH = "/metrics";
    private static final String CONTENT_TYPE = "text/plain; version=0.0.4; charset=utf-8";
    // One client that reads slowly must not keep out another.
    private static final int CONCURRENT_REQUESTS = 5;

    private final MetricsProperties properties;
    private final PrometheusMeterRegistry meters;
    private final SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("metrics-");
    private final AtomicBoolean running = new AtomicBoolean();

    private @Nullable HttpServer server;

    @Override
    public void start() {
        if (!properties.isEnabled()) {
            log.info("Metrics are off");
            return;
        }
        try {
            server = serve(HttpServer.create(new InetSocketAddress(properties.port()), 0));
        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Port %d for metrics is not available".formatted(properties.port()), exception);
        }
        running.set(true);
        log.info("Metrics are at port {}, path {}", properties.port(), PATH);
    }

    private HttpServer serve(HttpServer created) {
        executor.setConcurrencyLimit(CONCURRENT_REQUESTS);
        created.setExecutor(executor);
        created.createContext("/", this::answer);
        created.start();
        return created;
    }

    @Override
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
        executor.close();
        running.set(false);
        log.info("Stopped serving metrics");
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!PATH.equals(exchange.getRequestURI().getPath())) {
                exchange.sendResponseHeaders(HttpStatus.NOT_FOUND.value(), -1);
                return;
            }
            if (!HttpMethod.GET.matches(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(HttpStatus.METHOD_NOT_ALLOWED.value(), -1);
                return;
            }
            byte[] body = meters.scrape().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, CONTENT_TYPE);
            exchange.sendResponseHeaders(HttpStatus.OK.value(), body.length);
            exchange.getResponseBody().write(body);
        }
    }
}
