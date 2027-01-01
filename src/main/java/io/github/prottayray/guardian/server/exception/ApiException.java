package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.io.Serial;
import java.util.Map;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String message;
    private final ErrorCode code;
    private final transient Map<String, Object> properties;

    public ApiException(ErrorCode code, String message) {
        this(code, message, Map.of());
    }

    public ApiException(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.message = message;
        this.code = code;
        this.properties = Map.of();
    }

    public ApiException(ErrorCode code, String message, Map<String, Object> properties) {
        super(message);
        this.message = message;
        this.code = code;
        this.properties = properties;
    }
}
