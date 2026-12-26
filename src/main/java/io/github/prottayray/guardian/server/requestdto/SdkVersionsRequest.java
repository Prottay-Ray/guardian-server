package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record SdkVersionsRequest(
        @NotNull @Size(min = 1, max = Limits.VERSIONS_PER_REQUEST) List<@NotNull UUID> ids) {}
