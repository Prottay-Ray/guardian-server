package io.github.prottayray.guardian.server.model;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record Connector(@NotNull UUID fromStageKey, @NotNull UUID toStageKey) {}
