package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.EntityStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateServiceRequest(
        @Size(max = Limits.DESCRIPTION_LENGTH) String description,
        @Min(0) @Max(Limits.MAX_GRACE_PERIOD_MS) Long credentialRotationGracePeriodMs,
        EntityStatus status) {}
