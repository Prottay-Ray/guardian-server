package io.github.prottayray.guardian.server.model;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/*
 * Who a setting is for: some audiences, or the whole environment without the audiences that have a setting of their
 * own in the same flow.
 */
public record AudienceScope(Set<String> audienceIds, Set<String> excludedIds) {

    // The settings are all of the flow in the environment.
    public static AudienceScope of(List<String> audienceIds, Collection<List<String>> ofAllSettings) {
        Set<String> excluded = audienceIds.isEmpty()
                ? ofAllSettings.stream().flatMap(List::stream).collect(Collectors.toSet())
                : Set.of();
        return new AudienceScope(Set.copyOf(audienceIds), excluded);
    }

    public boolean overlaps(AudienceScope other) {
        if (coversWholeEnvironment() && other.coversWholeEnvironment()) {
            return true;
        }
        if (coversWholeEnvironment()) {
            return !excludedIds.containsAll(other.audienceIds);
        }
        return other.coversWholeEnvironment()
                ? other.overlaps(this)
                : !Collections.disjoint(audienceIds, other.audienceIds);
    }

    private boolean coversWholeEnvironment() {
        return audienceIds.isEmpty();
    }
}
