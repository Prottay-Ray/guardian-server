package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.util.Texts;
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
}
