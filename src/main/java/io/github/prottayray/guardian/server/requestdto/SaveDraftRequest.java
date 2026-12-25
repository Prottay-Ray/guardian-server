package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.model.AgentGraph;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// The arguments of the tool save_draft. An existing flow needs the version and revision that the agent has read, and a
// new one needs a project and a name.
public record SaveDraftRequest(
        @Nullable Long flowId,
        @Nullable Long versionId,
        @Nullable Long revision,
        @Nullable Long projectId,

        @Nullable @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) String name,

        @Nullable @Size(max = Limits.DESCRIPTION_LENGTH) String description,
        @NotNull @Valid AgentGraph graph) {}
