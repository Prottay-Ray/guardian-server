package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

public record ExplainFlowRequest(
        @NotNull Long flowId,
        @Nullable Long versionId,
        @Nullable Long compareWithVersionId) {}
