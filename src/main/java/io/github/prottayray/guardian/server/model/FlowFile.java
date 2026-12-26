package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ResolutionPolicy;
import io.github.prottayray.guardian.server.enums.StageType;
import io.github.prottayray.guardian.server.enums.StoragePolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/*
 * A version of a flow as tests of an application read it from a file. The SDK describes the format, refuses fields that
 * it does not know, and the order of the fields is that of its example. The annotations say what every file needs.
 */
public record FlowFile(
        @NotNull Integer formatVersion,
        @NotBlank @Size(max = Limits.NAME_LENGTH) String name,
        @Nullable Integer version,
        @NotNull Boolean contextPropagationEnabled,
        // Missing in files from before it existed, and then false.
        @Nullable Boolean sharesRequests,
        @NotNull @Size(max = Limits.STAGES_PER_FLOW) List<@NotNull @Valid FileStage> stages,
        @NotNull @Size(max = Limits.CONNECTORS_PER_FLOW) List<@NotNull @Valid FileConnector> connectors) {

    public static final int FORMAT_VERSION = 1;

    // Names the service, because IDs differ between installations. A person who writes the file can use any text as
    // key.
    public record FileStage(
            @NotBlank @Size(max = Limits.NAME_LENGTH) String stageKey,
            @NotBlank @Size(max = Limits.NAME_LENGTH) String name,
            @NotBlank @Size(max = Limits.NAME_LENGTH) String service,
            @Nullable StageType type,
            @Nullable StoragePolicy storagePolicy,
            @Nullable Long ttlMs,
            @Nullable List<@NotBlank String> contextWhitelist,
            @NotNull @Valid FileIdentifier identifier,
            @Nullable ValidatorSpec validator) {}

    public record FileIdentifier(
            @NotBlank String requestMatcher,
            @NotNull ResolutionPolicy resolutionPolicy,
            @Nullable String lookupParams,
            @Nullable String indexParams) {}

    public record FileConnector(
            @NotBlank String fromStageKey, @NotBlank String toStageKey) {}
}
