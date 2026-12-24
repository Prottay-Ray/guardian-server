package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// A flow ID edits an existing flow; without one, the project, name and description describe a new flow.
public record OpenSessionRequest(
        Long flowId,
        Long baseVersionId,
        Long projectId,

        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) String description) {}
