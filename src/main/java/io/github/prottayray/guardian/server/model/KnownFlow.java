package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.UUID;

// What an instance knows about a flow.
public record KnownFlow(long flowId, UUID versionId, EnforcementMode enforcementMode, boolean enabled) {}
