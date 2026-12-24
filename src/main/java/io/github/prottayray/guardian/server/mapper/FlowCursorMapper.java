package io.github.prottayray.guardian.server.mapper;

import io.github.prottayray.guardian.server.enums.FlowSort;
import io.github.prottayray.guardian.server.model.FlowCursor;
import io.github.prottayray.guardian.server.model.FlowOrder;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.Map;
import java.util.function.Function;

public final class FlowCursorMapper {

    private static final Map<FlowSort, Function<FlowResponse, Object>> SORT_VALUES = Map.of(
            FlowSort.NAME, FlowResponse::name,
            FlowSort.CREATED_AT, FlowResponse::createdAt,
            FlowSort.MODIFIED_AT, FlowResponse::modifiedAt,
            FlowSort.PUBLISHED_AT, FlowResponse::publishedAt,
            FlowSort.NEWEST_VERSION_MODIFIED_AT, flow -> flow.newestVersion().modifiedAt());

    private FlowCursorMapper() {}

    public static FlowCursor toCursor(FlowResponse flow, FlowOrder order) {
        return new FlowCursor(order, flow.id(), SORT_VALUES.get(order.sort()).apply(flow));
    }
}
