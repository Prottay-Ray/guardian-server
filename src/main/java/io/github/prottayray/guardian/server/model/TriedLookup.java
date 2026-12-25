package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.LookupResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "How Guardian looked for the run with values of the request")
public record TriedLookup(
        LookupResult result,

        @Schema(description = "What each stage that matches looked for. Usually there is one")
        List<Search> searches,

        @Schema(
                description =
                        "The runs of all steps until now, and by which values each could be found. One group that "
                                + "is the same is enough")
        List<SearchedRun> runs) {

    @Schema(name = "LookupSearch")
    public record Search(
            UUID stageKey,

            @Schema(description = "From the lookupParams of the stage")
            LookupValues values) {}

    @Schema(name = "SearchedRun")
    public record SearchedRun(
            @Schema(description = "The last stage of the run that was done")
            UUID stageKey,

            @Schema(description = "Whether it is the run in the cookie of the browser")
            boolean ofBrowser,

            boolean found,

            @Schema(description = "From the indexParams of the last stage")
            LookupValues values) {}
}
