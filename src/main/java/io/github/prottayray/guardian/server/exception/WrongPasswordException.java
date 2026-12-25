package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.io.Serial;

// Separate, because the attempt is recorded in the transaction that it ends.
public class WrongPasswordException extends ApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    public WrongPasswordException(String message) {
        super(ErrorCode.INVALID_CREDENTIALS, message);
    }
}
