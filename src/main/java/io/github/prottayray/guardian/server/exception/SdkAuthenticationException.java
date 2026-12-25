package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import io.github.prottayray.guardian.server.enums.SdkRejection;
import java.io.Serial;
import lombok.Getter;

// The client always sees the same message; the reason is only meant for the log.
@Getter
public class SdkAuthenticationException extends ApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final String MESSAGE = "SDK authentication failed";

    private final SdkRejection rejection;
    private final String reason;

    public SdkAuthenticationException(SdkRejection rejection, String reason) {
        super(ErrorCode.SDK_AUTHENTICATION_FAILED, MESSAGE);
        this.rejection = rejection;
        this.reason = reason;
    }

    public SdkAuthenticationException(SdkRejection rejection, String reason, Throwable cause) {
        super(ErrorCode.SDK_AUTHENTICATION_FAILED, MESSAGE, cause);
        this.rejection = rejection;
        this.reason = reason;
    }
}
