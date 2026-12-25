package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.enums.BodyProblem;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

// Reads a body as the SDK does.
record BodyReader(@Nullable Object value, @Nullable BodyProblem problem) {

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_LONG_FOR_INTS)
            .build();
    private static final MediaType OTHER_JSON = new MediaType("application", "*+json");

    static BodyReader read(String body, @Nullable MediaType type) {
        if (body.isEmpty()) {
            return new BodyReader(Map.of(), null);
        }
        if (type == null || !MediaType.APPLICATION_JSON.equalsTypeAndSubtype(type) && !OTHER_JSON.includes(type)) {
            return new BodyReader(null, BodyProblem.UNSUPPORTED_TYPE);
        }
        try {
            return new BodyReader(JSON.readValue(body, Object.class), null);
        } catch (JacksonException exception) {
            return new BodyReader(null, BodyProblem.INVALID_JSON);
        }
    }

    static @Nullable MediaType typeOf(Map<String, String> headers) {
        try {
            String type = headers.get("content-type");
            return type == null ? null : MediaType.parseMediaType(type);
        } catch (InvalidMediaTypeException exception) {
            return null;
        }
    }
}
