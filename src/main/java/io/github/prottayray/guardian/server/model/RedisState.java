package io.github.prottayray.guardian.server.model;

// The time is that of System.nanoTime.
public record RedisState(boolean wasReached, boolean isDown, long changedAt) {}
