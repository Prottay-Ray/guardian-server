package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/*
 * A flow ID puts the file into an existing flow, which keeps its project, name and description. Without one, the file
 * becomes a new flow of the project.
 */
public record ImportFlowRequest(
        @Schema(description = "The text of the file, unchanged. docs/reference/flow-file.md of guardian describes it")
        @NotBlank @Size(max = Limits.EDITOR_SESSION_CHARACTERS) String file,

        @Nullable Long flowId,
        @Nullable Long projectId,

        @Schema(description = "For a new flow. Without it, the flow gets the name from the file")
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) @Nullable String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description,

        @Schema(
                description = "IDs of the services to use, by their name in the file. Only needed for names that no "
                        + "service of the project has")
        @Size(max = Limits.STAGES_PER_FLOW) Map<String, @NotNull Long> services) {

    public ImportFlowRequest {
        services = Objects.requireNonNullElse(services, Map.of());
    }
}
