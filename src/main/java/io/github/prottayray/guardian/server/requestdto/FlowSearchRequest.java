package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.enums.FlowVersionStatus;
import io.github.prottayray.guardian.server.model.FlowFilter;
import io.github.prottayray.guardian.server.model.FlowOrder;
import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import org.springframework.data.domain.Sort;

public record FlowSearchRequest(
        @Schema(description = "Part of the flow name, ignoring case") @Size(max = Limits.NAME_LENGTH) String name,

        EntityStatus status,

        @Schema(description = "Whether the flow has a published version")
        Boolean published,

        FlowVersionStatus newestVersionStatus,

        @Schema(description = "A service with a stage in the newest or the published version")
        Long serviceId,

        @Schema(
                description = "Flows without the sorted value come last in both directions",
                defaultValue = "CREATED_AT")
        FlowSort sort,

        @Schema(defaultValue = "ASC") Sort.Direction direction) {

    public FlowSearchRequest {
        sort = Objects.requireNonNullElse(sort, FlowSort.CREATED_AT);
        direction = Objects.requireNonNullElse(direction, Sort.Direction.ASC);
    }

    public FlowFilter filter() {
        String namePart = Texts.blankToNull(name);
        return new FlowFilter(
                namePart == null ? null : namePart.strip(), status, published, newestVersionStatus, serviceId);
    }

    public FlowOrder order() {
        return new FlowOrder(sort, direction);
    }
}
