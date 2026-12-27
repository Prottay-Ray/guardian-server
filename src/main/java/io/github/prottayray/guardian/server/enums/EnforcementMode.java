package io.github.prottayray.guardian.server.enums;

// From the least strict to the strictest. The type in the database has the same order.
public enum EnforcementMode {
    CONTEXT_ONLY,
    MONITOR,
    ENFORCE;

    public EnforcementMode orLessStrict(EnforcementMode other) {
        return compareTo(other) <= 0 ? this : other;
    }
}
