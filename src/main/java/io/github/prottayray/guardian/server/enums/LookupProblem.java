package io.github.prottayray.guardian.server.enums;

// Why there are no values, neither to look for nor to find a run by.
public enum LookupProblem {
    // Usually because a value that it reads is missing.
    EXPRESSION_FAILED,
    NO_GROUPS,
    TOO_MANY_GROUPS,
    EMPTY_GROUP,
    EMPTY_TEXT,
    // Neither a text nor a whole number, true or false.
    UNSUPPORTED_VALUE,

    // Only for a run. A stage that searches with such an expression answers CANNOT_TRY.
    INVALID_EXPRESSION,
    NO_INDEX_PARAMS,
    IN_COOKIE,
    EXPIRED,
    ENDED
}
