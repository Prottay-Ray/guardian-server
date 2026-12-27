package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.mapper.FlowMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.responsedto.VersionResponse;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VersionResponseAssembler {

    private final ActorNameService actorNames;

    public VersionResponse toResponse(FlowVersion version) {
        return forVersions(List.of(version)).apply(version);
    }

    public Function<FlowVersion, VersionResponse> forVersions(List<FlowVersion> rows) {
        ActorNames names = actorNames.find(
                rows,
                row -> Stream.of(row.getCreatedBy(), row.getModifiedBy()),
                row -> Stream.of(row.getModifiedByAgentId()));
        log.debug("Loaded the actors of {} flow versions", rows.size());
        return version -> FlowMapper.toResponse(version, names);
    }
}
