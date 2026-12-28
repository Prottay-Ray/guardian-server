package io.github.prottayray.guardian.server.model;

import java.util.List;

// The managers are only there for somebody who cannot open the flow.
public record OtherFlow(
        long id, String name, long projectId, String projectName, boolean visible, List<String> managers) {}
