package io.github.prottayray.guardian.server.trial;

// A value that is there but cannot be used, such as a body that is no JSON. Only an expression that reads it fails.
final class UnreadableValueException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UnreadableValueException() {
        super("The value cannot be read");
    }
}
