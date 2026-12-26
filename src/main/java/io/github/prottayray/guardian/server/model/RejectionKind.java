package io.github.prottayray.guardian.server.model;

// Refused requests of SDKs that have the same reason and come from the same address.
public record RejectionKind(String reason, String address) {}
