package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.DeliveredVersion;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.repository.EarlierVersionRepository;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

// Protects flows that are switched on from losing a service. Without a project, the flows of all projects count.
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceUsageService {
    private final FlowRepository flows;
    private final EarlierVersionRepository earlierVersions;

    /*
     * An earlier version can be needed for a month: running flows still use it, and somebody may have to go back to it.
     * So whoever does not want to wait has to say so.
     */
    public void requireUnused(long serviceId, @Nullable Long projectId, boolean evenIfDelivered) {
        requireNotPublished(serviceId, projectId);
        if (!evenIfDelivered) {
            requireNotDelivered(serviceId, projectId);
        }
    }

    private void requireNotPublished(long serviceId, @Nullable Long projectId) {
        Page<FlowReference> users =
                flows.findPublishedWithService(serviceId, projectId, PageRequest.ofSize(Limits.FLOWS_PER_ERROR));
        log.debug("Service {} is used by {} flows that are switched on", serviceId, users.getTotalElements());
        if (!users.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_IN_USE,
                    "Flows that are switched on use this service",
                    Map.of("flows", users.getContent(), "flowCount", users.getTotalElements()));
        }
    }

    private void requireNotDelivered(long serviceId, @Nullable Long projectId) {
        List<DeliveredVersion> versions = earlierVersions.findEarlierWithService(serviceId, projectId);
        if (!versions.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_STILL_DELIVERED,
                    "Runs of earlier versions still use this service, and nobody could go back to these versions "
                            + "without it",
                    Map.of(
                            "versions",
                            versions.stream().limit(Limits.FLOWS_PER_ERROR).toList(),
                            "versionCount",
                            versions.size()));
        }
    }
}
