package io.github.prottayray.guardian.server.model;

import java.util.Set;

public record ServiceAvailability(Set<Long> knownIds, Set<Long> activeIds) {

    public boolean isKnown(long serviceId) {
        return knownIds.contains(serviceId);
    }

    public boolean isActive(long serviceId) {
        return activeIds.contains(serviceId);
    }
}
