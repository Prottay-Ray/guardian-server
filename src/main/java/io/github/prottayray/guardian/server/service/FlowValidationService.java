package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.validator.DraftValidator;
import io.github.prottayray.guardian.server.validator.FlowValidator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class FlowValidationService {

    private final ManagedServiceRepository services;

    public ValidationReport validate(FlowGraph graph) {
        return FlowValidator.validate(graph, availability(services.findAllById(graph.serviceIds())));
    }

    public void requireStorable(FlowGraph graph) {
        ServiceAvailability availability = availability(services.findAllById(graph.serviceIds()));
        requireValid(DraftValidator.validate(graph, availability));
    }

    public void requireFinalizable(FlowGraph graph) {
        requireValid(validate(graph));
    }

    // The shared lock stops a service from being deactivated until the publication commits.
    @Transactional(propagation = Propagation.MANDATORY)
    public void requirePublishable(FlowGraph graph) {
        ServiceAvailability availability = availability(services.findAllByIdForShare(graph.serviceIds()));
        requireValid(FlowValidator.validate(graph, availability));
    }

    private static ServiceAvailability availability(List<ManagedService> services) {
        return new ServiceAvailability(
                services.stream().map(ManagedService::getId).collect(Collectors.toSet()),
                services.stream()
                        .filter(ManagedService::isActive)
                        .map(ManagedService::getId)
                        .collect(Collectors.toSet()));
    }

    private static void requireValid(ValidationReport report) {
        log.debug(
                "Validation found {} errors and {} warnings",
                report.errors().size(),
                report.warnings().size());
        if (!report.isValid()) {
            throw new ApiException(
                    ErrorCode.FLOW_INVALID,
                    "The flow has validation errors",
                    Map.of("errors", report.errors(), "warnings", report.warnings()));
        }
    }
}
