package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowPublication;
import io.github.prottayray.guardian.server.entity.FlowSetting;
import io.github.prottayray.guardian.server.entity.PublicationState;
import io.github.prottayray.guardian.server.mapper.PublicationMapper;
import io.github.prottayray.guardian.server.mapper.SettingStartMapper;
import io.github.prottayray.guardian.server.model.ActorNames;
import io.github.prottayray.guardian.server.repository.FlowSettingRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.responsedto.FlowSettingResponse;
import io.github.prottayray.guardian.server.responsedto.PublicationResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Loads the version numbers and names of all rows at once, not per row.
@Slf4j
@Service
@RequiredArgsConstructor
public class PublicationResponseAssembler {

    private final FlowVersionRepository versions;
    private final FlowSettingRepository settings;
    private final ActorNameService actorNames;
    private final Clock clock;

    public Function<FlowPublication, PublicationResponse> forPublications(List<FlowPublication> rows) {
        ActorNames names = actorNames.find(
                rows, row -> Stream.of(row.getPublishedBy()), row -> Stream.of(row.getPublishedByAgentId()));
        Map<Long, Integer> versionNumbers =
                versionNumbers(rows.stream().flatMap(row -> Stream.of(row.getPreviousState(), row.getNewState())));
        return publication -> PublicationMapper.toResponse(publication, versionNumbers, names);
    }

    public Map<Long, List<FlowSettingResponse>> settingsByFlow(List<Long> flowIds) {
        List<FlowSetting> rows = settings.findByFlowIdInOrderByEnvironmentIdAscIdAsc(flowIds);
        log.debug("Loaded {} settings of {} flows", rows.size(), flowIds.size());
        ActorNames names = actorNames.find(
                rows,
                row -> Stream.of(row.getPublishedBy(), row.getModifiedBy()),
                row -> Stream.of(row.getPublishedByAgentId(), row.getModifiedByAgentId()));
        Map<Long, Integer> versionNumbers = versions.findNumbers(
                rows.stream().flatMap(SettingStartMapper::versionIds).collect(Collectors.toSet()));
        Instant now = clock.instant();
        return rows.stream()
                .collect(Collectors.groupingBy(
                        FlowSetting::getFlowId,
                        Collectors.mapping(
                                row -> PublicationMapper.toResponse(row, versionNumbers, names, now),
                                Collectors.toList())));
    }

    private Map<Long, Integer> versionNumbers(Stream<PublicationState> states) {
        return versions.findNumbers(states.filter(Objects::nonNull)
                .map(PublicationState::flowVersionId)
                .collect(Collectors.toSet()));
    }
}
