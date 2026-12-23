package io.github.prottayray.guardian.server.model;

// The version an editing session is based on, and the newest version of the flow at that time.
public record EditedVersion(long id, long revision, long latestVersionId) {}
