package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateFlowRequest(
        @Pattern(regexp = ValidationPatterns.NOT_BLANK) @Size(max = Limits.NAME_LENGTH) String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) String description,
        FlowStatus status,

        @Schema(description = "Moves the flow to another project")
        Long projectId) {

    @JsonIgnore
    public boolean isManagement() {
        return status != null || projectId != null;
    }
}
