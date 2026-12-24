package io.github.prottayray.guardian.server.model;

import org.jspecify.annotations.Nullable;

public record SdkIdentity(
        long serviceId,
        String serviceName,
        long environmentId,
        long credentialId,
        String instanceId,
        @Nullable String audienceId) {}
