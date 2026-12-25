package io.github.prottayray.guardian.server.model;

import java.time.Instant;

// What somebody wanted when they went to the identity provider. A confirmation is for the person who is signed in.
public record SsoAttempt(String returnTo, boolean isConfirmation, Instant startedAt) {}
