package io.github.prottayray.guardian.server.responsedto;

import io.github.prottayray.guardian.server.requestdto.CursorPageRequest;
import io.github.prottayray.guardian.server.util.CursorCodec;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;

// The factory methods expect the rows fetched with CursorPageRequest.fetchLimit().
public record CursorPageResponse<T>(List<T> items, @Nullable String nextCursor) {

    public static <E, T> CursorPageResponse<T> of(
            List<E> rows, CursorPageRequest request, ToLongFunction<E> id, Function<E, T> mapper) {
        CursorPageResponse<E> page = of(rows, request, row -> CursorCodec.encodeId(id.applyAsLong(row)));
        return new CursorPageResponse<>(page.items.stream().map(mapper).toList(), page.nextCursor);
    }

    public static <T> CursorPageResponse<T> of(List<T> rows, CursorPageRequest request, Function<T, String> cursor) {
        int limit = request.limit();
        if (rows.size() <= limit) {
            return new CursorPageResponse<>(rows, null);
        }
        return new CursorPageResponse<>(rows.subList(0, limit), cursor.apply(rows.get(limit - 1)));
    }
}
