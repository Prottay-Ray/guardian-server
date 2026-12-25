package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.mapper.ConfigurationMapper;
import io.github.prottayray.guardian.server.model.DeliverableVersion;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.SnapshotCursor;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.FlowVersionRepository;
import io.github.prottayray.guardian.server.requestdto.ConfigurationPageRequest;
import io.github.prottayray.guardian.server.responsedto.ConfigurationPageResponse;
import io.github.prottayray.guardian.server.responsedto.SdkEnvironmentResponse;
import io.github.prottayray.guardian.server.util.Hashing;
import java.util.List;
import java.util.Objects;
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
    private static final String NO_AUDIENCE = "";

    private final EnvironmentRepository environments;
    private final DatabaseClockRepository databaseClock;
    private final FlowVersionRepository versions;
    private final ConfigurationAssembler configurationAssembler;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public String currentSnapshotId(SdkIdentity caller) {
        return snapshotId(caller, findEnvironment(caller), findDeliverable(caller));
    }

    // Repeatable read keeps the snapshot ID and the graphs of one page consistent.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ConfigurationPageResponse getPage(SdkIdentity caller, ConfigurationPageRequest request) {
        SdkEnvironmentResponse environment = findEnvironment(caller);
        List<DeliverableVersion> deliverable = findDeliverable(caller);
        String snapshotId = snapshotId(caller, environment, deliverable);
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
        log.debug("Delivering {} of {} flow versions to {}", page.size(), deliverable.size(), caller);
        return new ConfigurationPageResponse(
                CONTRACT_VERSION,
                snapshotId,
                databaseClock.now(),
                environment,
                caller.audienceId(),
                configurationAssembler.assemble(page),
                nextCursor);
    }

    private static long requireSameSnapshot(SnapshotCursor cursor, String snapshotId) {
        if (!cursor.snapshotId().equals(snapshotId)) {
            throw new ApiException(
                    ErrorCode.SNAPSHOT_CHANGED, "The configuration changed, restart from the first page");
        }
        return cursor.afterVersionId();
    }

    private SdkEnvironmentResponse findEnvironment(SdkIdentity caller) {
        return ConfigurationMapper.toResponse(
                environments.findById(caller.environmentId()).orElseThrow());
    }

    private List<DeliverableVersion> findDeliverable(SdkIdentity caller) {
        return versions.findDeliverable(
                caller.serviceId(),
                caller.environmentId(),
                Objects.requireNonNullElse(caller.audienceId(), NO_AUDIENCE));
    }

    // Covers everything that can change in the response.
    private String snapshotId(
            SdkIdentity caller, SdkEnvironmentResponse environment, List<DeliverableVersion> deliverable) {
        String audienceId = Objects.requireNonNullElse(caller.audienceId(), NO_AUDIENCE);
        return Hashing.sha256Hex(
                jsonMapper.writeValueAsString(List.of(CONTRACT_VERSION, environment, audienceId, deliverable)));
    }
}
