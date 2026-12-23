package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.io.Serial;

public class InvalidCursorException extends ApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final String MESSAGE = "The cursor is invalid";

    public InvalidCursorException() {
        super(ErrorCode.INVALID_CURSOR, MESSAGE);
    }

    public InvalidCursorException(Throwable cause) {
        super(ErrorCode.INVALID_CURSOR, MESSAGE, cause);
    }
}
