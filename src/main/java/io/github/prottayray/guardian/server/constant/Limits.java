package io.github.prottayray.guardian.server.constant;

public final class Limits {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 100;

    public static final int FLOWS_PER_ERROR = 20;

    public static final int NAME_LENGTH = 128;
    public static final int DESCRIPTION_LENGTH = 2000;
    public static final int EMAIL_LENGTH = 320;
    public static final int MIN_PASSWORD_LENGTH = 12;
    public static final int MAX_PASSWORD_LENGTH = 128;
    public static final int PASSWORD_TOKEN_LENGTH = 128;
    public static final int PASSWORD_CODE_DIGITS = 6;
    public static final int PASSWORD_CODE_ATTEMPTS = 5;
    public static final long MAX_GRACE_PERIOD_MS = 31_536_000_000L;

    public static final long CLIENT_STORAGE_TTL_MS = 86_400_000L;
    public static final int RUN_DAYS = 30;
    public static final long RUN_MS = RUN_DAYS * CLIENT_STORAGE_TTL_MS;
    // The clocks of two instances can differ a little. The SDK allows this much for the end of every run, and for the
    // time limits of a stage when the run was in the cookie before it.
    public static final long CLOCK_TOLERANCE_MS = 5000;
    public static final int STAGES_PER_FLOW = 200;
    public static final int CONNECTORS_PER_FLOW = 2000;
    public static final int AUDIENCES_PER_SETTING = 100;
    public static final int AUDIENCE_SUGGESTIONS = 500;
    public static final int NETWORKS_PER_SERVICE = 100;
    public static final int MEMBER_CANDIDATES = 20;
    public static final int EXPRESSION_LENGTH = 4096;
    public static final int EDITOR_SESSION_CHARACTERS = 1_000_000;
    public static final int INSTANCES_PER_SERVICE = 5000;
    public static final int VERSIONS_PER_REQUEST = 100;
    public static final int VERSIONS_PER_REPORT = 200;
    public static final int DEFAULT_AGENT_TOKEN_DAYS = 30;
    public static final int MAX_AGENT_TOKEN_DAYS = 90;
    public static final int PROJECTS_PER_AGENT_TOKEN = 100;
    public static final int FLOWS_PER_AGENT_TOKEN = 100;
    public static final int ADDRESSES_PER_AGENT = 10;
    public static final int AGENT_ADDRESS_LENGTH = 300;
    public static final int AGENT_REGISTRATION_BYTES = 16 * 1024;
    public static final int MCP_BODY_BYTES = 1024 * 1024;
    public static final int TRIAL_STEPS = 20;
    public static final int TRIAL_HEADERS = 100;
    public static final int TRIAL_LINE_LENGTH = 8192;
    public static final int TRIAL_BODY_LENGTH = 64 * 1024;
    public static final int TRIAL_LENGTH = 256 * 1024;
    public static final int SDK_BODY_BYTES = 64 * 1024;

    // How long a client should wait when the server is busy.
    public static final int BUSY_RETRY_SECONDS = 2;

    private Limits() {}
}
