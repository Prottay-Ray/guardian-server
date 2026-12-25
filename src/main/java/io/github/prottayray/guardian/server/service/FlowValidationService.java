package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.entity.ManagedService;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.FlowGraph;
import io.github.prottayray.guardian.server.model.ServiceAvailability;
import io.github.prottayray.guardian.server.model.ValidationReport;
import io.github.prottayray.guardian.server.repository.ManagedServiceRepository;
import io.github.prottayray.guardian.server.repository.ProjectServiceAssignmentRepository;
import io.github.prottayray.guardian.server.validator.DraftValidator;
import io.github.prottayray.guardian.server.validator.FlowValidator;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private final ProjectServiceAssignmentRepository assignments;
    private final ProjectLockService projectLocks;
    private final ExpressionWorkService expressionWork;

    public ValidationReport validate(FlowGraph graph, long projectId) {
        expressionWork.requireRunning();
        return FlowValidator.validate(graph, availability(services.findAllById(graph.serviceIds()), projectId));
    }

    public void requireStorable(FlowGraph graph, long projectId) {
        ServiceAvailability availability = availability(services.findAllById(graph.serviceIds()), projectId);
        requireValid(DraftValidator.validate(graph, availability));
    }

    public void requireFinalizable(FlowGraph graph, long projectId) {
        requireValid(validate(graph, projectId));
    }

    // The shared locks stop a service from being deactivated or leaving the project until the publication commits.
    @Transactional(propagation = Propagation.MANDATORY)
    public void requirePublishable(FlowGraph graph, long projectId) {
        expressionWork.requireRunning();
        projectLocks.lockAssignments(projectId);
        ServiceAvailability availability = availability(services.findAllByIdForShare(graph.serviceIds()), projectId);
        requireValid(FlowValidator.validateFinalized(graph, availability));
    }

    private ServiceAvailability availability(List<ManagedService> found, long projectId) {
        Set<Long> knownIds = found.stream().map(ManagedService::getId).collect(Collectors.toSet());
        Set<Long> activeIds = found.stream()
                .filter(ManagedService::isActive)
                .map(ManagedService::getId)
                .collect(Collectors.toSet());
        return new ServiceAvailability(knownIds, activeIds, assignments.findServiceIds(projectId, knownIds));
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
