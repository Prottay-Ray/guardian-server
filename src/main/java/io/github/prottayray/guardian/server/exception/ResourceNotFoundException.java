package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.io.Serial;

public class ResourceNotFoundException extends ApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException(String resource) {
        super(ErrorCode.NOT_FOUND, resource + " not found");
    }
}
