package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.enums.AccessLevel;
import jakarta.validation.constraints.NotNull;

public record GrantAccessRequest(@NotNull AccessLevel accessLevel) {}
