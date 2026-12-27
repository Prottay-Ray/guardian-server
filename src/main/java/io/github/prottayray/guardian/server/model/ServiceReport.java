package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.EnforcementMode;
import java.util.List;
import java.util.stream.Stream;

// What the connected instances of a service say about one setting.
public record ServiceReport(
        long serviceId,
        String serviceName,
        EnforcementMode mode,
        boolean started,
        int connectedInstances,
        int reportingInstances,
        List<InstanceProblem> problems) {

    // While a version waits, no run uses it. After that, only an enforced flow answers requests with 503 when an
    // instance cannot use its version.
    public Stream<InstanceProblem> problemsThatCanBlock() {
        return started && mode == EnforcementMode.ENFORCE
                ? problems.stream().filter(InstanceProblem::stopsVersion)
                : Stream.empty();
    }

    public int silentInstances() {
        return connectedInstances - reportingInstances;
    }
}
