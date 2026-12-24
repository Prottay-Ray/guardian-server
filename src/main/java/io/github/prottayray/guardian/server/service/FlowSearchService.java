package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.mapper.FlowCursorMapper;
import io.github.prottayray.guardian.server.model.FlowCursor;
import io.github.prottayray.guardian.server.model.FlowOrder;
import io.github.prottayray.guardian.server.model.SessionIdentity;
import io.github.prottayray.guardian.server.repository.FlowSearchRepository;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.requestdto.FlowSearchRequest;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Repeatable read, because one response combines several queries that must see the same state.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FlowSearchService {

    private final FlowSearchRepository flows;
    private final FlowResponseAssembler responses;

    public CursorPageResponse<FlowResponse> search(
            FlowSearchRequest search, CursorPageRequest page, SessionIdentity caller) {
        FlowOrder order = search.order();
        FlowCursor after = page.hasCursor() ? FlowCursor.decode(page.cursor(), order) : null;
        List<Flow> rows = flows.find(search.filter(), caller, order, after, page.fetchLimit());
        log.debug("Found {} flows sorted by {} {}", rows.size(), order.sort(), order.direction());
        List<FlowResponse> items =
                rows.stream().map(responses.forFlows(rows, caller)).toList();
        return CursorPageResponse.of(
                items, page, flow -> FlowCursorMapper.toCursor(flow, order).encode());
    }
}
