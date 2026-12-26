package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record CountedNamesResponse(
        int count,

        @Schema(description = "The first three. One without a name only counts")
        List<String> names) {}
