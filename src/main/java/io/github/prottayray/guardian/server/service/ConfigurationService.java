package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.mapper.ConfigurationMapper;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.repository.DatabaseClockRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.VersionDeliveryRepository;
import io.github.prottayray.guardian.server.responsedto.FlowConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.SdkConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.SdkEnvironmentResponse;
import io.github.prottayray.guardian.server.responsedto.SdkVersionsResponse;
import io.github.prottayray.guardian.server.util.Hashing;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/*
 * Settings change and are small. Versions never change and are large. So an SDK asks for the settings again and again,
 * and for each version once.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConfigurationService {

    private static final String CONTRACT_VERSION = "1";

    private final EnvironmentRepository environments;
    private final DatabaseClockRepository databaseClock;
    private final VersionDeliveryRepository deliveries;
    private final ConfigurationAssembler configurationAssembler;
    private final JsonMapper jsonMapper;

    public SdkConfigurationResponse getConfiguration(SdkIdentity caller) {
        SdkEnvironmentResponse environment = ConfigurationMapper.toResponse(
                environments.findById(caller.environmentId()).orElseThrow());
        List<FlowConfigurationResponse> flows = deliveries.findFlows(caller).stream()
                .map(ConfigurationMapper::toResponse)
                .toList();
        log.debug("Delivering the settings of {} flows to {}", flows.size(), caller);
        return new SdkConfigurationResponse(
                CONTRACT_VERSION,
                snapshotId(caller, environment, flows),
                databaseClock.now(),
                environment,
                caller.audienceId(),
                flows);
    }

    public SdkVersionsResponse getVersions(SdkIdentity caller, List<UUID> requestedIds) {
        List<Long> versionIds = deliveries.findVersionIds(caller, requestedIds);
        log.debug("Delivering {} of {} versions to {}", versionIds.size(), requestedIds.size(), caller);
        return new SdkVersionsResponse(configurationAssembler.assemble(versionIds, caller.serviceId()));
    }

    // Covers everything that can change in the answer.
    private String snapshotId(
            SdkIdentity caller, SdkEnvironmentResponse environment, List<FlowConfigurationResponse> flows) {
        String audienceId = Objects.requireNonNullElse(caller.audienceId(), "");
        return Hashing.sha256Hex(
                jsonMapper.writeValueAsString(List.of(CONTRACT_VERSION, environment, audienceId, flows)));
    }
}
