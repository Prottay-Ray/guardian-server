package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.util.CursorCodec;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;

public record CursorPageResponse<T>(List<T> items, @Nullable String nextCursor) {

    // Expects the rows fetched with CursorPageRequest.fetchLimit().
    public static <E, T> CursorPageResponse<T> of(
            List<E> rows, CursorPageRequest request, ToLongFunction<E> id, Function<E, T> mapper) {
        int limit = request.limit();
        boolean hasMore = rows.size() > limit;
        List<E> page = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = hasMore ? CursorCodec.encodeId(id.applyAsLong(page.get(limit - 1))) : null;
        return new CursorPageResponse<>(page.stream().map(mapper).toList(), nextCursor);
    }
}
