package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.Environment;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.mapper.SdkInstanceMapper;
import io.github.prottayray.guardian.server.model.Caller;
import io.github.prottayray.guardian.server.model.SdkIdentity;
import io.github.prottayray.guardian.server.model.SdkInstance;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.properties.SdkProperties;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.SdkInstanceRepository;
import io.github.prottayray.guardian.server.responsedto.SdkConfigurationResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceConnectionResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceConnectionsResponse;
import io.github.prottayray.guardian.server.responsedto.ServiceInstanceListResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// Knows which instances of a service are connected, from the requests that they send anyway.
@Slf4j
@Service
@RequiredArgsConstructor
public class SdkInstanceService {

    private final ManagedServiceRepository services;
    private final ServiceAccessService serviceAccess;
    private final EnvironmentRepository environments;
    private final SdkInstanceRepository instances;
    private final RedisOutageService redis;
    private final SdkProperties properties;
    private final Clock clock;

    // The SDK gets its answer, also when nobody can record it.
    public void recordRequest(SdkIdentity caller, HttpServletRequest request, SdkConfigurationResponse answer) {
        boolean recorded = redis.ask(() -> {
                    instances.recordSnapshot(answer.snapshotId(), SdkInstanceMapper.toKnownFlows(answer.flows()));
                    instances.record(
                            new ServiceEnvironment(caller.serviceId(), caller.environmentId()),
                            SdkInstanceMapper.toInstance(caller, request, clock.instant()));
                    return true;
                })
                .orElse(false);
        log.debug("Recorded a request of {}: {}", caller, recorded);
    }

    public ServiceConnectionsResponse summarize(long serviceId, Caller caller) {
        serviceAccess.requireVisible(serviceId, caller);
        List<ServiceConnectionResponse> connections = environments.findAllByOrderByTypeAscIdAsc().stream()
                .map(environment -> summarize(serviceId, environment))
                .toList();
        return new ServiceConnectionsResponse(properties.url().isEmpty() ? null : properties.url(), connections);
    }

    public ServiceInstanceListResponse list(ServiceEnvironment service) {
        requireService(service.serviceId());
        if (!environments.existsById(service.environmentId())) {
            throw new ResourceNotFoundException("Environment");
        }
        Instant now = clock.instant();
        return new ServiceInstanceListResponse(instances.find(service, now).stream()
                .map(instance -> SdkInstanceMapper.toResponse(instance, instance.isConnected(now)))
                .toList());
    }

    public List<SdkInstance> findConnected(ServiceEnvironment service) {
        Instant now = clock.instant();
        return instances.find(service, now).stream()
                .filter(instance -> instance.isConnected(now))
                .toList();
    }

    public boolean isKnown(ServiceEnvironment service, String instanceId) {
        return instances.isKnown(service, instanceId);
    }

    private ServiceConnectionResponse summarize(long serviceId, Environment environment) {
        Instant now = clock.instant();
        List<SdkInstance> found = instances.find(new ServiceEnvironment(serviceId, environment.getId()), now);
        int connected = (int)
                found.stream().filter(instance -> instance.isConnected(now)).count();
        return new ServiceConnectionResponse(
                environment.getId(),
                connected,
                found.isEmpty() ? null : found.get(0).lastSeenAt());
    }

    private void requireService(long serviceId) {
        if (!services.existsById(serviceId)) {
            throw new ResourceNotFoundException("Service");
        }
    }
}
