package io.github.prottayray.guardian.server.model;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

public record ExpressionRead(
        @Schema(example = "request.body.amount") String name,

        @Schema(description = "Only the beginning of a long text, and null for a long list or object") @Nullable Object value,

        boolean shortened,

        @Schema(description = "There is no such value. An expression that needs it fails")
        boolean missing) {

    @Override
    public String toString() {
        return "ExpressionRead[" + name + "]";
    }
}
