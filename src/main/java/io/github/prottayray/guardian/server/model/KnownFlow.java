package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;

// What an instance knows about a flow.
public record KnownFlow(long flowId, long versionId, EnforcementMode enforcementMode, boolean enabled) {}
