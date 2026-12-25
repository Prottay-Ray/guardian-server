package io.github.prottayray.guardian.server.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// Two groups are the same when their names, and the types and contents of all their values are the same.
@Schema(description = "Values that together say which run is meant. The number 5 is not the text \"5\"")
public record ValueGroup(
        String name,

        @Schema(
                description =
                        "Texts, whole numbers, true and false. A long text ends after 500 characters, and a long list after 20 values")
        List<Object> values) {

    @Override
    public String toString() {
        return "ValueGroup[hidden]";
    }
}
