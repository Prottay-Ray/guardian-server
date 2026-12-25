package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ReplaceNetworksRequest(
        @Schema(description = "The revision that the caller has seen") @NotNull String revision,

        @Schema(description = "Leave empty to allow all networks") @NotNull @Size(max = Limits.NETWORKS_PER_SERVICE) List<@NotNull @Valid AllowedNetworkRequest> networks) {}
