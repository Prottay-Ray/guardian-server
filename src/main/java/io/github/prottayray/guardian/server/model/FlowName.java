package io.github.prottayray.guardian.server.model;

// Tells flows with the same name apart by their project.
public record FlowName(String name, long projectId, String projectName) {}
