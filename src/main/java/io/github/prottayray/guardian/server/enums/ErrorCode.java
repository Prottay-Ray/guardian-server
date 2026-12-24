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
    ENVIRONMENT_FIXED(HttpStatus.CONFLICT),
    ENVIRONMENT_IN_USE(HttpStatus.CONFLICT),
    PROJECT_IN_USE(HttpStatus.CONFLICT),
    LAST_PROJECT(HttpStatus.CONFLICT),
    SERVICE_NOT_IN_PROJECT(HttpStatus.CONFLICT),
    FLOW_ARCHIVED(HttpStatus.CONFLICT),
    FLOW_PUBLISHED(HttpStatus.CONFLICT),
    SETTING_EXISTS(HttpStatus.CONFLICT),
    STALE_EDIT(HttpStatus.CONFLICT),
    VERSION_NOT_DRAFT(HttpStatus.CONFLICT),
    VERSION_NOT_FINALIZED(HttpStatus.CONFLICT),
    SNAPSHOT_CHANGED(HttpStatus.CONFLICT),
    NOTHING_ENABLED(HttpStatus.UNPROCESSABLE_CONTENT),
    FLOW_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE);

    private final HttpStatus status;
}
