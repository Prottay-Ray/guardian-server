package io.github.prottayray.guardian.server.model;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/*
 * From when an audience starts new runs with a version, and with which version until then.
 * A flow can span services, so all of them have to change at the same moment, after each has loaded the version.
 */
public record VersionUse(
        Long versionId,
        boolean enabled,
        Instant effectiveAt,
        @Nullable Long previousVersionId) {

    // Twice the longest refresh interval of an SDK, so that each instance has two chances to load a version.
    private static final Duration LOADING_TIME = Duration.ofSeconds(60);

    public static VersionUse ofNewFlow(Long versionId, boolean enabled, Instant now) {
        return new VersionUse(versionId, enabled, now.plus(LOADING_TIME), null);
    }

    // The mode and the switch apply at once, so they change neither the time nor the previous version.
    public VersionUse changeTo(Long nextVersionId, boolean nextEnabled, Instant deliveredSince, Instant now) {
        if (nextVersionId.equals(versionId)) {
            return new VersionUse(versionId, nextEnabled, effectiveAt, previousVersionId);
        }
        boolean isEffective = !effectiveAt.isAfter(now);
        Instant loadedAt = latest(deliveredSince.plus(LOADING_TIME), now);
        if (!isEffective && previousVersionId == null) {
            // Nothing ran until now, so the SDKs may not know the flow at all, whatever was delivered before.
            loadedAt = latest(loadedAt, effectiveAt);
        }
        Long running = isEffective ? versionId : previousVersionId;
        boolean canFallBack = enabled && !nextVersionId.equals(running);
        return new VersionUse(nextVersionId, nextEnabled, loadedAt, canFallBack ? running : null);
    }

    private static Instant latest(Instant first, Instant second) {
        return first.isAfter(second) ? first : second;
    }
}
