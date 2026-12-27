package io.github.prottayray.guardian.server.responsedto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record MissingInstancesResponse(
        @Schema(
                description =
                        "NOT_CONFIRMED until the instance says that it has the version, NOT_REPORTED until it says that it can use it, SERVER_STORAGE_MISSING when its stages need a server-side storage that the instance does not have. Otherwise the problem that the instance reported, such as RULE_UNKNOWN",
                example = "NOT_CONFIRMED")
        String reason,

        int instances,

        @Schema(description = "Only for administrators, and empty for everybody else")
        List<String> instanceIds) {}
