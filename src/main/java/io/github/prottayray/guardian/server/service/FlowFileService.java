package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Flow;
import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.AccessLevel;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.FlowFileMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.ExportedFile;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ValidationIssue;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.util.StableJson;
import io.github.prottayray.guardian.server.util.Texts;
import io.github.prottayray.guardian.server.validator.FlowValidator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Exports a version for the tests of an application. guardian-java-sdk describes the format in docs/flow-file.md.
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FlowFileService {

    private final AccessService access;
    private final FlowVersionRepository versions;
    private final ManagedServiceRepository services;
    private final FlowGraphReader graphReader;

    public ExportedFile export(long flowId, long versionId, Caller caller) {
        Flow flow = access.requireFlow(flowId, AccessLevel.VIEWER, caller);
        FlowVersion version = versions.findByIdAndFlowId(versionId, flowId)
                .orElseThrow(() -> new ResourceNotFoundException("Flow version"));
        if (!version.isFinalized()) {
            throw new ApiException(ErrorCode.VERSION_NOT_FINALIZED, "Only a finalized version can be exported");
        }
        FlowGraph graph = graphReader.read(version);
        requireUniqueNames(graph);
        Map<Long, String> serviceNames = services.findAllById(graph.serviceIds()).stream()
                .collect(Collectors.toMap(ManagedService::getId, ManagedService::getName));
        log.debug("Exporting version {} of flow {}", versionId, flowId);
        return new ExportedFile(
                Texts.toFileName(flow.getName(), "flow-" + flowId) + ".json",
                StableJson.write(FlowFileMapper.toFile(flow, version, graph, serviceNames)));
    }

    // Only a version from before this rule can have equal names. Changing them here would give tests names that no log
    // and no metric has.
    private static void requireUniqueNames(FlowGraph graph) {
        List<ValidationIssue> issues = FlowValidator.findEqualNames(graph);
        if (!issues.isEmpty()) {
            throw new ApiException(
                    ErrorCode.FLOW_INVALID,
                    "Two stages of this version have the same name, and tests could not tell them apart. Rename one in "
                            + "a new version and export that",
                    Map.of("errors", issues, "warnings", List.of()));
        }
    }
}
