package io.github.prottayray.guardian.server.constant;

public final class ValidationPatterns {

    public static final String NOT_BLANK = ".*\\S.*";
    public static final String PASSWORD_CODE = "[0-9]{6}";
    public static final String SERVICE_NAME = "[a-z0-9][a-z0-9._-]*";

    public static final String AUDIENCE_ID = "[A-Za-z0-9._:-]{1,128}";

    private ValidationPatterns() {}
}
