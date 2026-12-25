package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.TriedStep;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record TriedFlowResponse(
        @Schema(description = "Of the graph that was tried. Null for a version") @Nullable Long editRevision,

        List<TriedStep> steps) {}
