package io.github.prottayray.guardian.server.enums;

public enum BodyProblem {
    // Only JSON and forms can be read.
    UNSUPPORTED_TYPE,
    // Also when a name is there twice.
    INVALID_JSON
}
