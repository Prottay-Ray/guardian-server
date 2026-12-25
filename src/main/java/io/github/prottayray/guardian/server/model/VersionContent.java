package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VersionContent(
        FlowGraph graph,
        FlowVersionStatus status,
        UUID sessionId,
        long editRevision,
        @Nullable Long agentTokenId) {}
