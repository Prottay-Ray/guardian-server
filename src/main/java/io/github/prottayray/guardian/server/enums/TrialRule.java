package io.github.prottayray.guardian.server.enums;

public enum TrialRule {
    MATCHER,
    RUN,
    ORDER,
    REPETITION,
    TOO_EARLY,
    TOO_LATE,
    REQUEST_CHECK,
    RESPONSE_CHECK,
    RESPONSE_STATUS,
    // Only for CANNOT_TRY.
    RESOLUTION,
    STORAGE
}
