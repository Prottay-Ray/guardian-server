package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.FlowReference;
import io.github.prottayray.guardian.server.repository.FlowRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

// Protects flows that are switched on from losing a service.
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceUsageService {

    private final FlowRepository flows;

    // Without a project, the flows of all projects count.
    public void requireUnused(long serviceId, @Nullable Long projectId, String message) {
        Page<FlowReference> users =
                flows.findPublishedWithService(serviceId, projectId, PageRequest.ofSize(Limits.FLOWS_PER_ERROR));
        log.debug("Service {} is used by {} flows that are switched on", serviceId, users.getTotalElements());
        if (!users.isEmpty()) {
            throw new ApiException(
                    ErrorCode.SERVICE_IN_USE,
                    message,
                    Map.of("flows", users.getContent(), "flowCount", users.getTotalElements()));
        }
    }
}
