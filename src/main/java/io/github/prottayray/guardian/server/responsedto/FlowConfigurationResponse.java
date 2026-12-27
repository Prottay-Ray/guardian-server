package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record FlowConfigurationResponse(
        long id,

        @Schema(description = "Flows only share requests with flows of the same project")
        long projectId,

        String name,
        boolean enabled,

        @Schema(
                description =
                        "The mode that applies now. While a version waits, it is the less strict one of the mode before and the new one")
        EnforcementMode enforcementMode,

        @Schema(
                description =
                        "What new runs use now. Null while the first version waits: then the flow does not run at all. Not among the version IDs when this version does not include the calling service")
        @Nullable UUID publishedVersionId,

        @Schema(
                description =
                        "The version that waits until all connected instances have it. Load it, and never start a run with it. Null when none waits. Not among the version IDs when it does not include the calling service")
        @Nullable UUID nextVersionId,

        @Schema(description = "What new runs use in an instance that cannot use the published version") @Nullable UUID previousVersionId,

        @Schema(
                description =
                        "The versions that a run can still use and that include the calling service, newest first")
        List<UUID> versionIds) {}
