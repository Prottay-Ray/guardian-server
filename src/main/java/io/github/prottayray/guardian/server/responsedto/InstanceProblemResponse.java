package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record InstanceProblemResponse(
        @Schema(
                description =
                        "SERVER_STORAGE_MISSING: the stage needs server-side storage, and the instances have none. STAGE_UNHANDLED: the "
                                + "matcher of the stage fits no handler of the application. Without a stage: "
                                + "MONITORED_BY_SERVICE, the setting has the mode ENFORCE, but the service only monitors "
                                + "the flow, by its own configuration. All others without a stage say why the "
                                + "instances cannot use the version: NOT_LOADED, RULE_UNKNOWN, EXPRESSION_INVALID, "
                                + "VERSION_INVALID, or another code of a later SDK",
                example = "STAGE_UNHANDLED")
        String code,

        @Nullable UUID stageKey,
        @Nullable String stageName,

        @Schema(description = "How many connected instances say so")
        int instances,

        @Schema(
                description = "Only when instances cannot use the version. True when all of them go on with an older "
                        + "one. False when at least one has none, so that it answers requests to these stages with "
                        + "503 in ENFORCE. Null when it is not known")
        @Nullable Boolean usesOlderVersion) {}
