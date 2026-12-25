package io.github.prottayray.guardian.server.enums;

public enum LookupResult {
    FOUND,
    NO_RUN,
    // Guardian never guesses, so it uses none of them.
    SEVERAL_RUNS,
    // The lookup parameters gave nothing to look for.
    NO_VALUES
}
