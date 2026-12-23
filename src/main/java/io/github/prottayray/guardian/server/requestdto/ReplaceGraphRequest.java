package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.model.FlowGraph;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record ReplaceGraphRequest(
        @NotNull Long editRevision, @NotNull @Valid FlowGraph graph) {}
