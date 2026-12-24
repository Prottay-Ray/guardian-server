package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;

public record PublicationStateResponse(
        List<String> audienceIds, long versionId, int version, EnforcementMode enforcementMode, boolean enabled) {}
