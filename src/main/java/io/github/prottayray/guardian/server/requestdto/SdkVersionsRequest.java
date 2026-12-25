package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SdkVersionsRequest(
        @NotEmpty @Size(max = Limits.VERSIONS_PER_REQUEST) List<@NotNull Long> ids) {}
