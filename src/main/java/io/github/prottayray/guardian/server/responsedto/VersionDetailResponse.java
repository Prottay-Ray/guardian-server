package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.model.FlowGraph;

public record VersionDetailResponse(VersionResponse version, FlowGraph graph) {}
