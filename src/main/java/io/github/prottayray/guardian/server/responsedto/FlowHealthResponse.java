package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record FlowHealthResponse(
        long environmentId,

        @Schema(
                description = "What connected instances cannot do. Empty does not mean that all is well: see the "
                        + "services and instances about which nothing is known")
        List<HealthProblemResponse> problems,

        @Schema(description = "Stages with at least one problem, each counted once")
        CountedNamesResponse failingStages,

        @Schema(description = "Services with instances that cannot use the version at all")
        CountedNamesResponse failingServices,

        @Schema(
                description = "Services that only monitor the flow, by their own configuration, although a setting "
                        + "has the mode ENFORCE")
        CountedNamesResponse monitoringServices,

        @Schema(
                description = "The worst of all settings with the mode ENFORCE whose version instances cannot use. "
                        + "False when at least one instance has no older version, so that it answers requests with 503 "
                        + "now. True when all of them go on with an older one. Null when it is not known, or when "
                        + "there is no such problem in ENFORCE")
        @Nullable Boolean usesOlderVersion,

        @Schema(description = "Services of the flow without a connected instance, so nothing is checked there")
        CountedNamesResponse missingServices,

        @Schema(description = "Connected instances that did not say lately whether the flow works")
        int silentInstances,

        @Schema(description = "All stages of the versions that are on")
        int stages,

        @Schema(description = "Those that got no request in the last 90 days, in the order of the flow")
        CountedNamesResponse stagesWithoutRequest) {}
