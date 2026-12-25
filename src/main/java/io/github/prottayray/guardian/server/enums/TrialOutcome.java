package io.github.prottayray.guardian.server.enums;

public enum TrialOutcome {
    // The request is a stage, and the run moves on.
    DONE,
    // The request reaches the application, but its answer says that the stage did not happen.
    NOT_DONE,
    BLOCKED,
    // Guardian lets the request through without checking it.
    NO_STAGE,
    SEVERAL_SERVICES,
    CANNOT_TRY
}
