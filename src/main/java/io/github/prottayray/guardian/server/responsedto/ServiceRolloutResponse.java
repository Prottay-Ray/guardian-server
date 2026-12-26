package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ServiceRolloutResponse(
        long settingId,
        long serviceId,
        String serviceName,

        @Schema(description = "Connected instances that this setting is for")
        int connectedInstances,

        @Schema(
                description =
                        "How many of them have the version, the mode and the switch of the setting. An instance confirms a change with its next request, up to 30 seconds after it received it")
        int updatedInstances,

        @Schema(
                description =
                        "How many connected instances told the server their state lately. About the others, nothing is known, so no problem does not mean that all is well")
        int reportingInstances,

        List<InstanceProblemResponse> problems) {}
