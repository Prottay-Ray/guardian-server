package io.github.prottayray.guardian.server.responsedto;

import java.util.UUID;

public record ConnectorConfigurationResponse(UUID fromStageKey, UUID toStageKey) {}
