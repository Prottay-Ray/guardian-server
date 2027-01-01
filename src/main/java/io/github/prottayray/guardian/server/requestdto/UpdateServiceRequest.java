package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record UpdateServiceRequest(
        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description,
        @Min(0) @Max(Limits.MAX_GRACE_PERIOD_MS) @Nullable Long credentialRotationGracePeriodMs,
        @Nullable EntityStatus status,

        @Schema(description = "Deactivates the service although runs of earlier versions still use it") @Nullable Boolean evenIfDelivered) {}
