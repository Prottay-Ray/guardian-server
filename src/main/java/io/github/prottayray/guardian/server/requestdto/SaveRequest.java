package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;

public record SaveRequest(@NotNull Long editRevision) {}
