package io.github.prottayray.guardian.server.responsedto;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record ServiceSetupResponse(
        List<ProjectServiceResponse> services,
        @Nullable ServiceConnectionsResponse connections,
        List<EnvironmentResponse> environments,
        String guide) {}
