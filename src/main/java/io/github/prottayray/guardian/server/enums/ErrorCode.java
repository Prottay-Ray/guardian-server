package io.github.prottayray.guardian.server.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    INVALID_CURSOR(HttpStatus.BAD_REQUEST),
    INVALID_PASSWORD_TOKEN(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    SDK_AUTHENTICATION_FAILED(HttpStatus.UNAUTHORIZED),
    ACCESS_DENIED(HttpStatus.FORBIDDEN),
    REAUTHENTICATION_REQUIRED(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    CONFLICT(HttpStatus.CONFLICT),
    LAST_ADMIN(HttpStatus.CONFLICT),
    SERVICE_IN_USE(HttpStatus.CONFLICT),
    STALE_EDIT(HttpStatus.CONFLICT),
    VERSION_NOT_DRAFT(HttpStatus.CONFLICT),
    VERSION_NOT_FINALIZED(HttpStatus.CONFLICT),
    SNAPSHOT_CHANGED(HttpStatus.CONFLICT),
    FLOW_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);

    private final HttpStatus status;
}
