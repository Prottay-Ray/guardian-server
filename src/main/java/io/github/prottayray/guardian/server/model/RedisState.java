package io.github.prottayray.guardian.server.model;

// Since when Redis works or not. The time is that of System.nanoTime.
public record RedisState(boolean wasReached, boolean isDown, long changedAt) {}
