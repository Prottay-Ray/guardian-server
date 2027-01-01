package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.constant.ValidationPatterns;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record CreateServiceRequest(
        @NotBlank @Size(max = Limits.NAME_LENGTH) @Pattern(
                regexp = ValidationPatterns.SERVICE_NAME,
                message = "must be lowercase letters, digits, '.', '_' or '-'")
        String name,

        @Size(max = Limits.DESCRIPTION_LENGTH) @Nullable String description,
        @Min(0) @Max(Limits.MAX_GRACE_PERIOD_MS) @Nullable Long credentialRotationGracePeriodMs) {}
