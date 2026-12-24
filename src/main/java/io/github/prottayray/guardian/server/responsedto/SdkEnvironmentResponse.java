package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.enums.EnvironmentType;

public record SdkEnvironmentResponse(long id, String name, EnvironmentType type) {}
