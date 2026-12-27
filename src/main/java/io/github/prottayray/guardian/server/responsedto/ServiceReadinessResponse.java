package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ServiceReadinessResponse(
        long serviceId,
        String serviceName,

        @Schema(description = "Connected instances that the setting is for")
        int connectedInstances,

        @Schema(description = "How many of them have the version and can use it")
        int readyInstances,

        List<MissingInstancesResponse> missing,

        @Schema(
                description =
                        "Instances that went away while the version waited. It does not wait for them, but they may still serve users with the version from before. An instance is known for an hour after its last request")
        int lostInstances,

        @Schema(description = "Only for administrators, and empty for everybody else")
        List<String> lostInstanceIds) {}
