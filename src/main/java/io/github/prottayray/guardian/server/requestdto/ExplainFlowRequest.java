package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

// The arguments of the tool explain_flow.
public record ExplainFlowRequest(
        @NotNull Long flowId,
        @Nullable Long versionId,
        @Nullable Long compareWithVersionId) {}
