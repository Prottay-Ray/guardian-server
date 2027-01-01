package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.util.Texts;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record IdentifierSpec(
        @Nullable String requestMatcher,
        @Nullable ResolutionPolicy resolutionPolicy,
        @Nullable String lookupParams,
        @Nullable String indexParams) {

    public IdentifierSpec {
        requestMatcher = Texts.blankToNull(requestMatcher);
        lookupParams = Texts.blankToNull(lookupParams);
        indexParams = Texts.blankToNull(indexParams);
    }

    // DraftValidator requires these two whenever a stage has an identifier.
    public String requiredMatcher() {
        return Objects.requireNonNull(requestMatcher);
    }

    public ResolutionPolicy requiredResolution() {
        return Objects.requireNonNull(resolutionPolicy);
    }

    // For services that never receive a request of the stage. They remove what its run left in the index.
    public IdentifierSpec withoutRequests() {
        return new IdentifierSpec(null, resolutionPolicy, null, indexParams);
    }
}
