package io.github.prottayray.guardian.server.service;

import io.github.prottayray.guardian.server.exception.DataFailures;
import io.github.prottayray.guardian.server.model.FlowEnvironment;
import io.github.prottayray.guardian.server.model.InstanceReports;
import io.github.prottayray.guardian.server.model.ServiceEnvironment;
import io.github.prottayray.guardian.server.repository.InstanceReportRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

// Empty when Redis does not answer, because what the database knows is still useful then.
@Slf4j
@Service
@RequiredArgsConstructor
public class InstanceReportService {

    private final InstanceReportRepository reports;
    private final Clock clock;

    public Optional<InstanceReports> find(Collection<ServiceEnvironment> services, Collection<FlowEnvironment> flows) {
        try {
            return Optional.of(reports.find(services, flows, clock.instant()));
        } catch (DataAccessException exception) {
            if (!DataFailures.isOutage(exception)) {
                throw exception;
            }
            log.error("Answered without saying what works in the instances. {}", DataFailures.describe(exception));
            return Optional.empty();
        }
    }
}
