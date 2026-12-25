package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

public record AllowedNetwork(NetworkRange range, @Nullable String description) {}
