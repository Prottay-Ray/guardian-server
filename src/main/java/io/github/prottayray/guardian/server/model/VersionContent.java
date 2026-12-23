package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.util.UUID;

public record VersionContent(FlowGraph graph, FlowVersionStatus status, UUID editorSessionId, long editorRevision) {}
