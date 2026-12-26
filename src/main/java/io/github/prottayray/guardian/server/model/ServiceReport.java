package io.github.prottayray.guardian.server.model;

import java.util.List;

// What the connected instances of a service say about one setting.
public record ServiceReport(
        long serviceId,
        String serviceName,
        int connectedInstances,
        int reportingInstances,
        List<InstanceProblem> problems) {

    public int silentInstances() {
        return connectedInstances - reportingInstances;
    }
}
