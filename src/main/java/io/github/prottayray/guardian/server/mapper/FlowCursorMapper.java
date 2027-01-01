package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.model.FlowCursor;
import io.github.prottayray.guardian.server.model.FlowOrder;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.util.Lookup;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class FlowCursorMapper {

    private static final Map<FlowSort, Function<FlowResponse, Object>> SORT_VALUES = Map.of(
            FlowSort.NAME, FlowResponse::name,
            FlowSort.CREATED_AT, FlowResponse::createdAt,
            FlowSort.MODIFIED_AT, FlowResponse::modifiedAt,
            FlowSort.PUBLISHED_AT, FlowCursorMapper::lastPublishedAt,
            FlowSort.NEWEST_VERSION_MODIFIED_AT, flow -> flow.newestVersion().modifiedAt());

    private FlowCursorMapper() {}

    public static FlowCursor toCursor(FlowResponse flow, FlowOrder order) {
        return new FlowCursor(
                order, flow.id(), Lookup.require(SORT_VALUES, order.sort()).apply(flow));
    }

    private static @Nullable Instant lastPublishedAt(FlowResponse flow) {
        return flow.settings().stream()
                .map(FlowSettingResponse::publishedAt)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }
}
