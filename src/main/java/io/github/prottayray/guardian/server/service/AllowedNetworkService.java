package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.enums.AuditAction;
import io.github.prottayray.guardian.server.exception.ResourceNotFoundException;
import io.github.prottayray.guardian.server.exception.StaleEditException;
import io.github.prottayray.guardian.server.mapper.AllowedNetworkMapper;
import io.github.prottayray.guardian.server.mapper.AuditMapper;
import io.github.prottayray.guardian.server.model.AllowedNetwork;
import io.github.prottayray.guardian.server.model.AuditEntry;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.repository.AllowedNetworkRepository;
import io.github.prottayray.guardian.server.repository.EnvironmentRepository;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.requestdto.ReplaceNetworksRequest;
import io.github.prottayray.guardian.server.responsedto.AllowedNetworkListResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AllowedNetworkService {

    private static final String SERVICE_RESOURCE = "Service";
    private static final String ENVIRONMENT_RESOURCE = "Environment";

    private final ManagedServiceRepository services;
    private final EnvironmentRepository environments;
    private final AllowedNetworkRepository allowedNetworks;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public AllowedNetworkListResponse list(ServiceEnvironment target) {
        if (!services.existsById(target.serviceId())) {
            throw new ResourceNotFoundException(SERVICE_RESOURCE);
        }
        if (!environments.existsById(target.environmentId())) {
            throw new ResourceNotFoundException(ENVIRONMENT_RESOURCE);
        }
        return AllowedNetworkMapper.toResponse(allowedNetworks.find(target));
    }

    // The whole list changes at once. Adding one network after another would shut out the others in between.
    public AllowedNetworkListResponse replace(ServiceEnvironment target, ReplaceNetworksRequest request, long actorId) {
        services.findByIdForUpdate(target.serviceId())
                .orElseThrow(() -> new ResourceNotFoundException(SERVICE_RESOURCE));
        // The environment cannot be deleted until the change commits.
        environments
                .findByIdForShare(target.environmentId())
                .orElseThrow(() -> new ResourceNotFoundException(ENVIRONMENT_RESOURCE));
        List<AllowedNetwork> networks = AllowedNetworkMapper.toNetworks(request.networks());
        List<AllowedNetwork> before = allowedNetworks.find(target);
        if (!AllowedNetworkMapper.revisionOf(before).equals(request.revision())) {
            throw new StaleEditException("The networks were changed by someone else");
        }
        allowedNetworks.replace(target, networks, actorId);
        audit.recordChange(
                AuditEntry.of(AuditAction.ALLOWED_NETWORKS_REPLACED, target.serviceId())
                        .inEnvironment(target.environmentId()),
                AuditMapper.describe(before),
                AuditMapper.describe(networks));
        log.info("User {} set {} allowed networks for {}", actorId, networks.size(), target);
        return AllowedNetworkMapper.toResponse(allowedNetworks.find(target));
    }
}
