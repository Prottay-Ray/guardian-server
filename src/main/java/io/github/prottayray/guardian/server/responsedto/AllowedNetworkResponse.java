package io.github.prottayray.guardian.server.responsedto;

import org.jspecify.annotations.Nullable;

public record AllowedNetworkResponse(
        String network, @Nullable String description) {}
