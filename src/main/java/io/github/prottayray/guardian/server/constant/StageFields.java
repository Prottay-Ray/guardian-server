package io.github.prottayray.guardian.server.constant;

// Paths of graph fields as they appear in the API, used to locate validation issues.
public final class StageFields {

    public static final String NAME = "name";
    public static final String SERVICE_ID = "serviceId";
    public static final String TYPE = "type";
    public static final String CONTEXT_STORAGE_POLICY = "contextStoragePolicy";
    public static final String TTL_MS = "ttlMs";
    public static final String CONTEXT_WHITELIST = "contextWhitelist";
    public static final String POSITION = "position";

    public static final String IDENTIFIER = "identifier";
    public static final String REQUEST_MATCHER = "identifier.requestMatcher";
    public static final String RESOLUTION_POLICY = "identifier.resolutionPolicy";
    public static final String LOOKUP_PARAMS = "identifier.lookupParams";
    public static final String INDEX_PARAMS = "identifier.indexParams";

    public static final String VALIDATOR = "validator";
    public static final String DELAY_MIN_MS = "validator.delayMinMs";
    public static final String DELAY_MAX_MS = "validator.delayMaxMs";
    public static final String REPEAT_MIN = "validator.repeatMin";
    public static final String REPEAT_MAX = "validator.repeatMax";
    public static final String REQUEST_VALIDATOR = "validator.requestValidator";
    public static final String RESPONSE_VALIDATOR = "validator.responseValidator";

    private StageFields() {}
}
