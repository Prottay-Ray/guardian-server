package io.github.prottayray.guardian.server.enums;

// Where a run is kept after a stage: only in its encrypted cookie, or in the Redis of the SDK.
public enum StoragePolicy {
    CLIENT,
    SERVER
}
