package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record InstanceProblemResponse(
        @Schema(
                description =
                        "SERVER_STORAGE_MISSING: the stage needs server-side storage, and the instances have none. STAGE_UNHANDLED: the "
                                + "matcher of the stage fits no handler of the application. Without a stage, why the "
                                + "instances cannot use the version: NOT_LOADED, RULE_UNKNOWN, EXPRESSION_INVALID, "
                                + "VERSION_INVALID, or another code of a later SDK",
                example = "STAGE_UNHANDLED")
        String code,

        @Nullable UUID stageKey,
        @Nullable String stageName,

        @Schema(description = "How many connected instances say so")
        int instances) {}
