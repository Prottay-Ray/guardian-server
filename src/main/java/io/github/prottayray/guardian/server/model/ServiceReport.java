package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;
import java.util.stream.Stream;

// What the connected instances of a service say about one setting.
public record ServiceReport(
        long serviceId,
        String serviceName,
        EnforcementMode mode,
        int connectedInstances,
        int reportingInstances,
        List<InstanceProblem> problems) {

    // Only an enforced flow answers requests with 503 when an instance cannot use its version.
    public Stream<InstanceProblem> problemsThatCanBlock() {
        return mode == EnforcementMode.ENFORCE
                ? problems.stream().filter(InstanceProblem::stopsVersion)
                : Stream.empty();
    }

    public int silentInstances() {
        return connectedInstances - reportingInstances;
    }
}
