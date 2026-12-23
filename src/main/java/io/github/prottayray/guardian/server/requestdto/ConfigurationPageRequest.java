package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.model.SnapshotCursor;
import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Objects;
import java.util.Optional;

public record ConfigurationPageRequest(
        String cursor,

        @Schema(defaultValue = "" + Limits.DEFAULT_SDK_PAGE_SIZE) @Min(1) @Max(Limits.MAX_PAGE_SIZE) Integer limit) {

    public ConfigurationPageRequest {
        limit = Objects.requireNonNullElse(limit, Limits.DEFAULT_SDK_PAGE_SIZE);
    }

    public Optional<SnapshotCursor> snapshotCursor() {
        return Optional.ofNullable(Texts.blankToNull(cursor)).map(SnapshotCursor::decode);
    }
}
