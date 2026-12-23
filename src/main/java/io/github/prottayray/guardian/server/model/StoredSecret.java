package io.github.prottayray.guardian.server.model;

// Exactly one of the two values is present.
public record StoredSecret(String reference, String ciphertext) {}
