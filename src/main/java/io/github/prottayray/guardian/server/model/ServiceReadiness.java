package io.github.prottayray.guardian.server.model;

import java.util.List;

// The version does not wait for the lost ones, which went away in the meantime. But they may still serve users.
public record ServiceReadiness(
        long serviceId,
        String serviceName,
        int connectedInstances,
        List<MissingInstance> missing,
        List<String> lostInstanceIds) {

    public boolean isReady() {
        return missing.isEmpty();
    }
}
