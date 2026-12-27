package io.github.prottayray.guardian.server.requestdto;

import jakarta.validation.constraints.NotNull;

public record StartVersionRequest(@NotNull Long revision) {}
