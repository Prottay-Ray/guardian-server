package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/*
 * A version of a flow as tests of an application read it from a file. The SDK describes the format, refuses fields that
 * it does not know, and the order of the fields is that of its example.
 */
public record FlowFile(
        int formatVersion,
        String name,
        int version,
        boolean contextPropagationEnabled,
        List<FileStage> stages,
        List<Connector> connectors) {

    public static final int FORMAT_VERSION = 1;

    // Names the service, because IDs differ between installations.
    public record FileStage(
            UUID stageKey,
            String name,
            String service,
            StageType type,
            @Nullable StoragePolicy storagePolicy,
            @Nullable Long ttlMs,
            @Nullable List<String> contextWhitelist,
            IdentifierSpec identifier,
            @Nullable ValidatorSpec validator) {}
}
