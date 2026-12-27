package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record SettingRolloutResponse(
        long settingId,
        SettingStartResponse start,

        @Schema(
                description =
                        "False for up to 90 seconds after Redis or all servers were down. Then nobody knows yet which instances are there, so no version starts by itself")
        boolean instancesKnown,

        @Schema(description = "One entry for each service of the version")
        List<ServiceReadinessResponse> services,

        @Schema(
                description =
                        "What cancelling goes back to. Null when it removes the setting, and when the version has started")
        @Nullable PublicationStateResponse cancelRestores) {}
