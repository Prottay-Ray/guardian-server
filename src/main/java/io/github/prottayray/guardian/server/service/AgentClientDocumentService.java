package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AgentSignInProblem;
import io.github.prottayray.guardian.server.exception.AgentSignInException;
import io.github.prottayray.guardian.server.model.AgentClientMetadata;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Reads the description that a program has at its address. Only hosts that the deployment lists get here.
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentClientDocumentService {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int MOST_BYTES = 16 * 1024;
    private static final int OK = 200;

    // A redirect could lead to a host that is not listed.
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final JsonMapper jsonMapper;

    public AgentClientMetadata read(URI address) {
        HttpRequest request = HttpRequest.newBuilder(address)
                .timeout(TIMEOUT)
                .header("Accept", "application/json")
                .build();
        try {
            return parse(client.sendAsync(request, BodyHandlers.ofInputStream()).join());
        } catch (IOException | CompletionException | JacksonException exception) {
            log.warn(
                    "Cannot read the description of a coding agent at {}: {}",
                    address.getHost(),
                    exception.getClass().getSimpleName());
            throw new AgentSignInException(AgentSignInProblem.CLIENT_UNREADABLE, exception);
        }
    }

    // The timeout of the request ends with its headers. Closing the body also stops whoever still reads it.
    private AgentClientMetadata parse(HttpResponse<InputStream> response) throws IOException {
        try (InputStream body = response.body()) {
            if (response.statusCode() != OK) {
                throw new IOException("Status " + response.statusCode());
            }
            byte[] bytes = CompletableFuture.supplyAsync(() -> readStart(body))
                    .orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS)
                    .join();
            AgentClientMetadata metadata =
                    bytes.length > MOST_BYTES ? null : jsonMapper.readValue(bytes, AgentClientMetadata.class);
            if (metadata == null) {
                throw new IOException("Too long or empty");
            }
            return metadata;
        }
    }

    private static byte[] readStart(InputStream body) {
        try {
            return body.readNBytes(MOST_BYTES + 1);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
