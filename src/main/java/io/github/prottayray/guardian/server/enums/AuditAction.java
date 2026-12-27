package io.github.prottayray.guardian.server.enums;

import java.util.EnumSet;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

// The names are stored and part of the API, so they never change. There is one for each thing that people can do.
@SuppressWarnings("PMD.ExcessivePublicCount")
@Getter
@RequiredArgsConstructor
public enum AuditAction {
    SIGNED_IN(AuditObject.USER),
    EMERGENCY_SIGNED_IN(AuditObject.USER),
    SIGN_IN_FAILED(AuditObject.USER),
    SIGNED_OUT(AuditObject.USER),
    PASSWORD_CHECK_FAILED(AuditObject.USER),
    PASSWORD_CHANGED(AuditObject.USER),
    PASSWORD_LINK_CREATED(AuditObject.USER),
    PASSWORD_LINK_REQUESTED(AuditObject.USER),
    PASSWORD_SET(AuditObject.USER),
    USER_CREATED(AuditObject.USER),
    USER_UPDATED(AuditObject.USER),
    USER_LINKED(AuditObject.USER),
    PROJECT_CREATED(AuditObject.PROJECT),
    PROJECT_UPDATED(AuditObject.PROJECT),
    PROJECT_DELETED(AuditObject.PROJECT),
    PROJECT_MEMBER_SET(AuditObject.PROJECT),
    PROJECT_MEMBER_REMOVED(AuditObject.PROJECT),
    PROJECT_SERVICE_ADDED(AuditObject.PROJECT),
    PROJECT_SERVICE_REMOVED(AuditObject.PROJECT),
    FLOW_CREATED(AuditObject.FLOW),
    FLOW_UPDATED(AuditObject.FLOW),
    FLOW_DELETED(AuditObject.FLOW),
    FLOW_MEMBER_SET(AuditObject.FLOW),
    FLOW_MEMBER_REMOVED(AuditObject.FLOW),
    DRAFT_SAVED(AuditObject.FLOW),
    DRAFT_DELETED(AuditObject.FLOW),
    VERSION_FINALIZED(AuditObject.FLOW),
    SETTING_CREATED(AuditObject.FLOW),
    SETTING_UPDATED(AuditObject.FLOW),
    SETTING_REMOVED(AuditObject.FLOW),
    VERSION_STARTED(AuditObject.FLOW),
    VERSION_STARTED_ANYWAY(AuditObject.FLOW),
    PUBLICATION_CANCELLED(AuditObject.FLOW),
    SERVICE_CREATED(AuditObject.SERVICE),
    SERVICE_UPDATED(AuditObject.SERVICE),
    CREDENTIAL_ISSUED(AuditObject.SERVICE),
    CREDENTIAL_ROTATED(AuditObject.SERVICE),
    CREDENTIAL_REVOKED(AuditObject.SERVICE),
    ALLOWED_NETWORKS_REPLACED(AuditObject.SERVICE),
    ENVIRONMENT_CREATED(AuditObject.ENVIRONMENT),
    ENVIRONMENT_UPDATED(AuditObject.ENVIRONMENT),
    ENVIRONMENT_DELETED(AuditObject.ENVIRONMENT),
    AGENT_TOKEN_CREATED(AuditObject.AGENT_TOKEN),
    AGENT_TOKEN_REVOKED(AuditObject.AGENT_TOKEN),
    SECRETS_RE_ENCRYPTED(AuditObject.MASTER_KEY),
    SIGN_IN_FAILURES_OMITTED(AuditObject.AUDIT_LOG),
    AUDIT_EVENTS_REMOVED(AuditObject.AUDIT_LOG);

    // Guardian itself starts a version, also at once after an agent published it.
    private static final Set<AuditAction> OPEN_TO_AGENTS =
            EnumSet.of(FLOW_CREATED, DRAFT_SAVED, VERSION_FINALIZED, SETTING_CREATED, SETTING_UPDATED, VERSION_STARTED);

    private final AuditObject object;

    // Everything else needs a person, also when it is new.
    public boolean isOpenToAgents() {
        return OPEN_TO_AGENTS.contains(this);
    }
}
