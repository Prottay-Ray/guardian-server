package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.util.Texts;

public record IdentifierSpec(
        String requestMatcher, ResolutionPolicy resolutionPolicy, String lookupParams, String indexParams) {

    public IdentifierSpec {
        requestMatcher = Texts.blankToNull(requestMatcher);
        lookupParams = Texts.blankToNull(lookupParams);
        indexParams = Texts.blankToNull(indexParams);
    }
}
