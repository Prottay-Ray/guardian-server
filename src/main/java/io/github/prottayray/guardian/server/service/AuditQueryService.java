package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AuditEvent;
import io.github.prottayray.guardian.server.model.AuditFilter;
import io.github.prottayray.guardian.server.repository.AuditEventRepository;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditEventRepository events;
    private final FlowPublicationRepository publications;

    public CursorPageResponse<AuditEventResponse> list(AuditFilter filter, CursorPageRequest page) {
        List<AuditEvent> rows = events.find(filter, page.idBeforeCursor(), page.fetchLimit());
        List<Long> publicationIds = rows.stream()
                .map(AuditEvent::publicationId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, FlowPublication> publicationsById = publications.findAllById(publicationIds).stream()
                .collect(Collectors.toMap(FlowPublication::getId, Function.identity()));
        log.debug("Listed {} entries of the audit log", rows.size());
        return CursorPageResponse.of(
                rows,
                page,
                AuditEvent::id,
                event -> AuditMapper.toResponse(
                        event, event.publicationId() == null ? null : publicationsById.get(event.publicationId())));
    }
}
