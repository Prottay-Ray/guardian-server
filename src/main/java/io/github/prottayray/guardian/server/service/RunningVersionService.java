package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.RunningVersion;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Loads many versions with their stages and services at once.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RunningVersionService {

    private final FlowVersionRepository versions;
    private final ManagedServiceRepository services;
    private final FlowGraphReader graphReader;

    // By their ID.
    public Map<Long, RunningVersion> find(Collection<Long> versionIds) {
        List<FlowVersion> rows = versions.findAllById(versionIds);
        Map<Long, FlowGraph> graphs = graphReader.readAll(rows);
        Set<Long> serviceIds = graphs.values().stream()
                .flatMap(graph -> graph.serviceIds().stream())
                .collect(Collectors.toSet());
        Map<Long, String> serviceNames = services.findAllById(serviceIds).stream()
                .collect(Collectors.toMap(ManagedService::getId, ManagedService::getName));
        log.debug("Loaded {} versions with {} services", rows.size(), serviceIds.size());
        return rows.stream()
                .collect(Collectors.toMap(
                        FlowVersion::getId,
                        version ->
                                new RunningVersion(version.getRandomId(), graphs.get(version.getId()), serviceNames)));
    }
}
