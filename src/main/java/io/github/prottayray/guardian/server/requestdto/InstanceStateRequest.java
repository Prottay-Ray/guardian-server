package io.github.prottayray.guardian.server.requestdto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.prottayray.guardian.server.constant.Limits;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

// A newer SDK can send more, and what this server knows still counts.
@JsonIgnoreProperties(ignoreUnknown = true)
public record InstanceStateRequest(
        @Schema(
                description =
                        "The type of the server-side storage that is set up for runs, also while it is down. Null for none. The server does not have to know the type",
                example = "REDIS")
        @Pattern(regexp = "[A-Z][A-Z0-9_]{0,63}") @Nullable String serverSideStorage,

        @Schema(
                description =
                        "The publishedVersionId of every flow, also before effectiveAt, and previousVersionId while new runs use it. When there are more, those with a problem first")
        @NotNull @Size(max = Limits.VERSIONS_PER_REPORT) List<@NotNull @Valid VersionStateRequest> versions) {}
