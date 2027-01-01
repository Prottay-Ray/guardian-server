package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// A flow ID edits an existing flow; without one, the project, name and description describe a new flow.
public record OpenSessionRequest(
        @Nullable Long flowId,
        @Nullable Long baseVersionId,
        @Nullable Long projectId,

        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) @Nullable String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description) {}
