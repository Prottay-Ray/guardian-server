package io.github.prottayray.guardian.server.requestdto;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.util.CursorCodec;
import io.github.prottayray.guardian.server.util.Texts;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Objects;
import org.springframework.data.domain.Limit;

public record CursorPageRequest(
        String cursor,

        @Schema(defaultValue = "" + Limits.DEFAULT_PAGE_SIZE) @Min(1) @Max(Limits.MAX_PAGE_SIZE) Integer limit) {

    public CursorPageRequest {
        limit = Objects.requireNonNullElse(limit, Limits.DEFAULT_PAGE_SIZE);
    }

    public boolean hasCursor() {
        return Texts.blankToNull(cursor) != null;
    }

    public long idAfterCursor() {
        return CursorCodec.decodeId(cursor, 0);
    }

    public long idBeforeCursor() {
        return CursorCodec.decodeId(cursor, Long.MAX_VALUE);
    }

    // One row more than requested reveals whether another page exists.
    public Limit fetchLimit() {
        return Limit.of(limit + 1);
    }
}
