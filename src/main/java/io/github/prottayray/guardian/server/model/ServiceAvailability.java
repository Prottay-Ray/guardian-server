package io.github.prottayray.guardian.server.model;

import java.util.Set;

public record ServiceAvailability(Set<Long> knownIds, Set<Long> activeIds, Set<Long> assignedIds) {

    public boolean isKnown(long serviceId) {
        return knownIds.contains(serviceId);
    }

    public boolean isActive(long serviceId) {
        return activeIds.contains(serviceId);
    }

    public boolean isAssigned(long serviceId) {
        return assignedIds.contains(serviceId);
    }
}
