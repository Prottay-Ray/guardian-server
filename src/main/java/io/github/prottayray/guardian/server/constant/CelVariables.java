package io.github.prottayray.guardian.server.constant;

public final class CelVariables {

    public static final String REQUEST = "request";
    public static final String RESPONSE = "response";
    public static final String CONTEXT = "context";
    public static final String REQUEST_METHOD = REQUEST + ".method";
    public static final String REQUEST_PATH = REQUEST + ".path";
    public static final String REQUEST_SEGMENTS = REQUEST + ".segments";
    public static final String REQUEST_HEADERS = REQUEST + ".headers";
    public static final String RESPONSE_HEADERS = RESPONSE + ".headers";

    private CelVariables() {}
}
