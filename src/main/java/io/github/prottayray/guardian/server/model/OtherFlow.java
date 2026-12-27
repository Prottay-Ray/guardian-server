package io.github.prottayray.guardian.server.model;

import java.util.List;

// A flow for somebody who sees one of its services. The managers are only there when they cannot open it.
public record OtherFlow(
        long id, String name, long projectId, String projectName, boolean visible, List<String> managers) {}
