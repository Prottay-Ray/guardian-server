package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.FlowVersion;
import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.entity.Stage;
import io.github.prottayray.guardian.server.entity.StageConnector;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.ConfigurationMapper;
import io.github.prottayray.guardian.server.model.DeliverableVersion;
import io.github.prottayray.guardian.server.model.SnapshotCursor;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.StageConnectorRepository;
import io.github.prottayray.guardian.server.repository.StageRepository;
import io.github.prottayray.guardian.server.requestdto.ConfigurationPageRequest;
import io.github.prottayray.guardian.server.responsedto.ConfigurationPageResponse;
import io.github.prottayray.guardian.server.responsedto.FlowVersionConfigurationResponse;
import io.github.prottayray.guardian.server.util.Hashing;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigurationService {

    private static final String CONTRACT_VERSION = "1";

    private final FlowVersionRepository versions;
    private final StageRepository stages;
    private final StageConnectorRepository connectors;
    private final ManagedServiceRepository services;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public String currentSnapshotId(long serviceId) {
        return snapshotId(versions.findDeliverable(serviceId));
    }

    // Repeatable read keeps the snapshot ID and the graphs of one page consistent.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ConfigurationPageResponse getPage(long serviceId, ConfigurationPageRequest request) {
        List<DeliverableVersion> deliverable = versions.findDeliverable(serviceId);
        String snapshotId = snapshotId(deliverable);
        long afterVersionId = request.snapshotCursor()
                .map(cursor -> requireSameSnapshot(cursor, snapshotId))
                .orElse(0L);
        List<DeliverableVersion> remaining = deliverable.stream()
                .filter(row -> row.versionId() > afterVersionId)
                .toList();
        List<DeliverableVersion> page =
                remaining.stream().limit(request.limit()).toList();
        String nextCursor = remaining.size() > page.size()
                ? new SnapshotCursor(snapshotId, page.get(page.size() - 1).versionId()).encode()
                : null;
        log.debug("Delivering {} of {} flow versions to service {}", page.size(), deliverable.size(), serviceId);
        return new ConfigurationPageResponse(CONTRACT_VERSION, snapshotId, load(page), nextCursor);
    }

    private static long requireSameSnapshot(SnapshotCursor cursor, String snapshotId) {
        if (!cursor.snapshotId().equals(snapshotId)) {
            throw new ApiException(
                    ErrorCode.SNAPSHOT_CHANGED, "The configuration changed, restart from the first page");
        }
        return cursor.afterVersionId();
    }

    private String snapshotId(List<DeliverableVersion> deliverable) {
        return Hashing.sha256Hex(CONTRACT_VERSION + jsonMapper.writeValueAsString(deliverable));
    }

    private List<FlowVersionConfigurationResponse> load(List<DeliverableVersion> page) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Long> versionIds = page.stream().map(DeliverableVersion::versionId).toList();
        Map<Long, FlowVersion> versionsById = versions.findAllById(versionIds).stream()
                .collect(Collectors.toMap(FlowVersion::getId, Function.identity()));
        List<Stage> stageRows = stages.findByVersions(versionIds);
        Map<Long, List<Stage>> stagesByVersion =
                stageRows.stream().collect(Collectors.groupingBy(Stage::getFlowVersionId));
        Map<Long, List<StageConnector>> connectorsByVersion = connectors.findByVersions(versionIds).stream()
                .collect(Collectors.groupingBy(StageConnector::getFlowVersionId));
        Map<Long, String> serviceNames = serviceNames(stageRows);
        return page.stream()
                .map(row -> ConfigurationMapper.toResponse(
                        row,
                        versionsById.get(row.versionId()),
                        stagesByVersion.get(row.versionId()),
                        connectorsByVersion.getOrDefault(row.versionId(), List.of()),
                        serviceNames))
                .toList();
    }

    private Map<Long, String> serviceNames(List<Stage> stageRows) {
        Set<Long> serviceIds = stageRows.stream().map(Stage::getServiceId).collect(Collectors.toSet());
        return services.findAllById(serviceIds).stream()
                .collect(Collectors.toMap(ManagedService::getId, ManagedService::getName));
    }
}
