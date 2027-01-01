package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.enums.FlowStatus;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.model.FlowFilter;
import io.github.prottayray.guardian.server.model.FlowOrder;
import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;

public record FlowSearchRequest(
        @Schema(description = "Part of the flow name, ignoring case") @Size(max = Limits.NAME_LENGTH) @Nullable String name,

        @Nullable FlowStatus status,

        @Schema(description = "Whether the flow is switched on in an environment, or in the given one") @Nullable Boolean published,

        @Schema(description = "Used together with published, which is true unless given") @Nullable Long environmentId,

        @Nullable FlowVersionStatus newestVersionStatus,

        @Schema(description = "A service with a stage in the newest or a published version") @Nullable Long serviceId,

        @Nullable Long projectId,

        @Schema(description = "Whether the caller has access to the flow, but not to its project") @Nullable Boolean sharedWithMe,

        @Schema(
                description = "Flows without the sorted value come last in both directions",
                defaultValue = "CREATED_AT")
        @Nullable FlowSort sort,

        @Schema(defaultValue = "ASC") Sort.@Nullable Direction direction) {

    public FlowFilter filter() {
        String namePart = Texts.blankToNull(name);
        return new FlowFilter(
                namePart == null ? null : namePart.strip(),
                status,
                published == null && environmentId != null ? Boolean.TRUE : published,
                environmentId,
                newestVersionStatus,
                serviceId,
                projectId,
                sharedWithMe);
    }

    public FlowOrder order() {
        return new FlowOrder(
                Objects.requireNonNullElse(sort, FlowSort.CREATED_AT),
                Objects.requireNonNullElse(direction, Sort.Direction.ASC));
    }
}
