package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.mapper.AuditEventMapper;
import io.github.prottayray.guardian.server.model.AuditEvent;
import io.github.prottayray.guardian.server.model.AuditFilter;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.repository.AuditEventRepository;
import io.github.prottayray.guardian.server.repository.FlowPublicationRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.responsedto.AuditEventResponse;
import io.github.prottayray.guardian.server.responsedto.CursorPageResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    private final FlowVersionRepository versions;

    // The token of an agent can be limited to projects and flows, and then only gets what is about them.
    public CursorPageResponse<AuditEventResponse> list(AuditFilter filter, CursorPageRequest page, Caller caller) {
        List<AuditEvent> rows = events.find(
                filter.limitedTo(caller.selection().orElse(null)), page.idBeforeCursor(), page.fetchLimit());
        List<Long> publicationIds = rows.stream()
                .map(AuditEvent::publicationId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, FlowPublication> publicationsById = publications.findAllById(publicationIds).stream()
                .collect(Collectors.toMap(FlowPublication::getId, Function.identity()));
        Map<Long, Integer> versionNumbers = versions.findNumbers(publicationsById.values().stream()
                .flatMap(publication -> Stream.of(publication.getPreviousState(), publication.getNewState()))
                .filter(Objects::nonNull)
                .map(PublicationState::flowVersionId)
                .collect(Collectors.toSet()));
        log.debug("Listed {} entries of the audit log", rows.size());
        return CursorPageResponse.of(
                rows,
                page,
                AuditEvent::id,
                event -> AuditEventMapper.toResponse(
                        event,
                        event.publicationId() == null ? null : publicationsById.get(event.publicationId()),
                        versionNumbers));
    }
}
