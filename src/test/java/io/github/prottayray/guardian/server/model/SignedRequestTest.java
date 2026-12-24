package io.github.prottayray.guardian.server.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SignedRequestTest {

    @Test
    void whenPublishedVectorsAreSigned_thenSignaturesMatch() throws IOException {
        try (InputStream file = getClass().getResourceAsStream("/hmac-vectors.json")) {
            JsonNode vectors = JsonMapper.builder().build().readTree(file).path("vectors");
            assertThat(vectors.size()).isPositive();
            for (JsonNode vector : vectors) {
                SignedRequest request = new SignedRequest(
                        vector.path("method").asString(),
                        vector.path("path").asString(),
                        vector.path("query").asString(),
                        vector.path("body").asString().getBytes(StandardCharsets.UTF_8),
                        vector.path("serviceName").asString(),
                        vector.path("credentialId").asString(),
                        vector.path("timestamp").asString(),
                        vector.path("nonce").asString(),
                        vector.path("instanceId").asString(),
                        vector.path("audienceId").asString(null));

                assertThat(request.canonicalForm())
                        .isEqualTo(vector.path("canonicalForm").asString());
                assertThat(request.sign(Base64.getUrlDecoder()
                                .decode(vector.path("secret").asString())))
                        .isEqualTo(vector.path("signature").asString());
            }
        }
    }
}
