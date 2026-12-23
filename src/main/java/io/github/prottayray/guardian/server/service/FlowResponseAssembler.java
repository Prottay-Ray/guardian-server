package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.responsedto.FlowResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Loads what responses need beyond their own row, once for all rows of a list.
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowResponseAssembler {

    private final FlowVersionRepository versions;
    private final ActorNameService actorNames;

    public FlowResponse toResponse(Flow flow) {
        return forFlows(List.of(flow)).apply(flow);
    }

    public VersionResponse toResponse(FlowVersion version) {
        return forVersions(List.of(version)).apply(version);
    }

    public Function<Flow, FlowResponse> forFlows(List<Flow> rows) {
        List<Long> publishedIds = rows.stream()
                .map(Flow::getPublishedVersionId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, FlowVersion> published = byFlowId(versions.findAllById(publishedIds));
        Map<Long, FlowVersion> newest =
                byFlowId(versions.findNewest(rows.stream().map(Flow::getId).toList()));
        ActorNames names = actorNames.find(rows, flow -> Stream.of(flow.getPublishedBy()));
        log.debug("Loaded the versions of {} flows", rows.size());
        return flow -> FlowMapper.toResponse(flow, published.get(flow.getId()), newest.get(flow.getId()), names);
    }

    public Function<FlowVersion, VersionResponse> forVersions(List<FlowVersion> rows) {
        ActorNames names = actorNames.find(rows, row -> Stream.of(row.getCreatedBy(), row.getModifiedBy()));
        return version -> FlowMapper.toResponse(version, names);
    }

    public Function<FlowPublication, PublicationResponse> forPublications(List<FlowPublication> rows) {
        ActorNames names = actorNames.find(rows, row -> Stream.of(row.getPublishedBy()));
        return publication -> FlowMapper.toResponse(publication, names);
    }

    private static Map<Long, FlowVersion> byFlowId(List<FlowVersion> rows) {
        return rows.stream().collect(Collectors.toMap(FlowVersion::getFlowId, Function.identity()));
    }
}
