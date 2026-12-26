package io.github.prottayray.guardian.server.model;

import java.util.UUID;

// A version as SDKs name it, and its flow.
public record VersionReference(UUID randomId, long flowId) {}
