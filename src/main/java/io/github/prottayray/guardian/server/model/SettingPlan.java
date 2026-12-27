package io.github.prottayray.guardian.server.model;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/*
 * When a setting starts. Without a time, it waits until the instances of its audiences have the version. newRuns says
 * what each audience starts new runs with until then.
 */
public record SettingPlan(
        Map<String, NewRuns> newRuns,
        Instant waitingSince,
        @Nullable Instant startedAt) {}
