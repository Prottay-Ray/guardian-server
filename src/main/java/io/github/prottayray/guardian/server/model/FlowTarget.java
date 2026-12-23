package io.github.prottayray.guardian.server.model;

// The ID is null until a new flow is saved for the first time.
public record FlowTarget(Long id, String name, String description) {}
