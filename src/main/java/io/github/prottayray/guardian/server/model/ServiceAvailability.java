package io.github.prottayray.guardian.server.model;

import java.util.Set;

// Of the services that a flow uses: those that exist, are active, and are assigned to its project.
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
