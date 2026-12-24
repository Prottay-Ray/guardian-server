package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.RedemptionResult;

// The authentication version is the one that the link was issued for, and only set when the link was accepted.
public record PasswordRedemption(RedemptionResult result, long authenticationVersion) {}
