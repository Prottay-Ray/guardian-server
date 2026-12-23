package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.io.Serial;

public class StaleEditException extends ApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    public StaleEditException(String message) {
        super(ErrorCode.STALE_EDIT, message);
    }
}
