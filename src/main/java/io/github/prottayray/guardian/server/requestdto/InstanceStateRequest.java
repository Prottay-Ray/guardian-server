package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

// A newer SDK can send more, and what this server knows still counts.
@JsonIgnoreProperties(ignoreUnknown = true)
public record InstanceStateRequest(
        @Schema(description = "Whether the instance has a Redis for runs. True also while that Redis is down") @NotNull Boolean hasRedis,

        @Schema(
                description =
                        "The publishedVersionId of every flow, also before effectiveAt, and previousVersionId while new runs use it. When there are more, those with a problem first")
        @NotNull @Size(max = Limits.VERSIONS_PER_REPORT) List<@NotNull @Valid VersionStateRequest> versions) {}
