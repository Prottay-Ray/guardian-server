package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.BodyProblem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;
import org.jspecify.annotations.Nullable;

@Schema(description = "What expressions see as request")
public record SeenRequest(
        String method,

        @Schema(
                description = "Repeated slashes count as one. Null for a path with . or .. in it, also when they are "
                        + "encoded. Every expression that reads it then fails")
        @Nullable String path,

        Map<String, String> headers,
        Map<String, String> query,

        @Schema(description = "An empty object when there is no body") @Nullable Object body,

        @Schema(description = "Why the body cannot be read. Every expression that reads it then fails") @Nullable BodyProblem bodyProblem) {

    @Override
    public String toString() {
        return "SeenRequest[hidden]";
    }
}
