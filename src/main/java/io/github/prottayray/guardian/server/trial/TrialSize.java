package io.github.prottayray.guardian.server.trial;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.exception.ApiException;
import io.github.prottayray.guardian.server.model.HttpHeader;
import io.github.prottayray.guardian.server.model.TrialStart;
import io.github.prottayray.guardian.server.model.TrialStep;
import java.util.List;
import org.jspecify.annotations.Nullable;

final class TrialSize {

    private TrialSize() {}

    static void requireAcceptable(@Nullable TrialStart start, List<TrialStep> steps) {
        long size = start == null ? 0 : ValueView.weightOf(start.context());
        for (TrialStep step : steps) {
            size += step.request().target().length()
                    + step.request().body().length()
                    + step.response().body().length()
                    + sizeOf(step.request().headers())
                    + sizeOf(step.response().headers())
                    + ValueView.weightOf(step.stores());
        }
        if (size > Limits.TRIAL_LENGTH) {
            throw new ApiException(
                    ErrorCode.INVALID_REQUEST,
                    "The steps have more than " + Limits.TRIAL_LENGTH
                            + " characters in all. Try fewer or shorter ones");
        }
    }

    private static long sizeOf(List<HttpHeader> headers) {
        return headers.stream()
                .mapToLong(header -> header.name().length() + header.value().length())
                .sum();
    }
}
