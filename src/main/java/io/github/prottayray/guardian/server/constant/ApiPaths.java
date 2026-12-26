package io.github.prottayray.guardian.server.constant;

public final class ApiPaths {

    public static final String AUTH = "/api/v1/auth";
    public static final String LOGIN = AUTH + "/login";
    public static final String LOGOUT = AUTH + "/logout";
    public static final String CSRF = AUTH + "/csrf";
    public static final String AUTH_OPTIONS = AUTH + "/options";
    public static final String FORGOT_PASSWORD = AUTH + "/forgot-password";
    public static final String SET_PASSWORD = AUTH + "/set-password";
    public static final String SET_PASSWORD_CHECK = SET_PASSWORD + "/check";
    public static final String SSO = AUTH + "/sso";
    public static final String SSO_CALLBACK = SSO + "/callback";
    public static final String SSO_LOGOUT = SSO + "/backchannel-logout";
    public static final String USERS = "/api/v1/users";
    public static final String SERVICES = "/api/v1/services";
    public static final String CREDENTIALS = SERVICES + "/{serviceId}/credentials";
    public static final String ALLOWED_NETWORKS =
            SERVICES + "/{serviceId}/environments/{environmentId}/allowed-networks";
    public static final String SERVICE_CONNECTIONS = SERVICES + "/{serviceId}/connections";
    public static final String SERVICE_INSTANCES = SERVICES + "/{serviceId}/environments/{environmentId}/instances";
    public static final String ENVIRONMENTS = "/api/v1/environments";
    public static final String PROJECTS = "/api/v1/projects";
    public static final String PROJECT_MEMBERS = PROJECTS + "/{projectId}";
    public static final String FLOWS = "/api/v1/flows";
    public static final String FLOW_VERSIONS = FLOWS + "/{flowId}/versions";
    public static final String FLOW_SETTINGS = FLOWS + "/{flowId}/environments/{environmentId}/settings";
    public static final String FLOW_ROLLOUT = FLOWS + "/{flowId}/environments/{environmentId}/rollout";
    public static final String PUBLICATION_CHECK = FLOWS + "/{flowId}/environments/{environmentId}/publication-check";
    public static final String FLOW_MEMBERS = FLOWS + "/{flowId}";
    public static final String EDITOR_SESSIONS = "/api/v1/editor-sessions";
    public static final String AUDIT_EVENTS = "/api/v1/audit-events";
    public static final String AGENT_TOKENS = "/api/v1/agent-tokens";
    public static final String MASTER_KEYS = "/api/v1/master-keys";
    public static final String MCP = "/mcp";
    public static final String AGENT_CONNECTIONS = "/api/v1/agent-connections";
    public static final String AGENT_SIGN_IN = MCP + "/oauth";
    public static final String AGENT_AUTHORIZE = AGENT_SIGN_IN + "/authorize";
    public static final String AGENT_TOKEN = AGENT_SIGN_IN + "/token";
    public static final String AGENT_REVOKE = AGENT_SIGN_IN + "/revoke";
    public static final String AGENT_REGISTER = AGENT_SIGN_IN + "/register";
    public static final String PROTECTED_RESOURCE = "/.well-known/oauth-protected-resource";
    public static final String AUTHORIZATION_SERVER = "/.well-known/oauth-authorization-server";
    public static final String SDK = "/sdk/v1";
    public static final String SDK_FLOWS = SDK + "/flows";
    public static final String SDK_FLOW_VERSIONS = SDK + "/flow-versions";

    public static final String SDK_INSTANCE_STATE = SDK + "/instance-state";
    public static final String ACTUATOR = "/actuator";
    public static final String HEALTH_PATTERN = ACTUATOR + "/health/**";
    public static final String SDK_PATTERN = "/sdk/**";

    private ApiPaths() {}
}
