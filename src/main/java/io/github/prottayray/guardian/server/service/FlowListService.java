package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowHealthResponse;
import io.github.prottayray.guardian.server.responsedto.FlowListItemResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Not in a transaction, so that the list does not keep a database connection while it waits for Redis.
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowListService {

    private final FlowSearchService search;
    private final FlowHealthService health;

    public CursorPageResponse<FlowListItemResponse> list(
            FlowSearchRequest request, CursorPageRequest page, Caller caller) {
        CursorPageResponse<FlowResponse> found = search.search(request, page, caller);
        // Only of flows that the caller can see.
        List<Long> flowIds = found.items().stream().map(FlowResponse::id).toList();
        Optional<Map<Long, List<FlowHealthResponse>>> known = health.find(flowIds);
        log.debug("Listed {} flows, and whether they work: {}", flowIds.size(), known.isPresent());
        return new CursorPageResponse<>(
                found.items().stream()
                        .map(flow -> FlowMapper.toListItem(
                                flow,
                                known.map(byFlow -> byFlow.getOrDefault(flow.id(), List.of()))
                                        .orElse(null)))
                        .toList(),
                found.nextCursor());
    }
}
