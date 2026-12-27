package io.github.prottayray.guardian.server.model;

// A connected instance for which a version waits, and what is missing.
public record MissingInstance(String instanceId, String reason) {}
