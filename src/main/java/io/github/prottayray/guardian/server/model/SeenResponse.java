package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.BodyProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import org.jspecify.annotations.Nullable;

@Schema(description = "What expressions see as response")
public record SeenResponse(
        int statusCode,
        Map<String, String> headers,
        @Nullable Object body,
        @Nullable BodyProblem bodyProblem) {

    @Override
    public String toString() {
        return "SeenResponse[hidden]";
    }
}
