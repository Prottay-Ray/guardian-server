-- With a token, a coding agent acts for a person and with less than their rights. Tokens are never deleted, because
-- the history names them.
CREATE TABLE agent_token (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_user (id) ON DELETE RESTRICT,
    name VARCHAR(128) NOT NULL CHECK (length(trim(name)) > 0),
    token_hash CHAR(64) NOT NULL UNIQUE,
    -- The one of the account when the token was created. The token ends when it changes, as sessions do.
    authentication_version BIGINT NOT NULL,
    read_only BOOLEAN NOT NULL,
    -- Says that there is no limit. Without it, a token whose only project is deleted would suddenly reach all others.
    all_projects BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    revoked_by BIGINT REFERENCES app_user (id) ON DELETE RESTRICT,
    last_used_at TIMESTAMPTZ,
    last_used_address INET,
    CHECK (expires_at > created_at AND expires_at <= created_at + INTERVAL '90 days'),
    CHECK ((revoked_at IS NULL) = (revoked_by IS NULL)),
    CHECK ((last_used_at IS NULL) = (last_used_address IS NULL))
);
CREATE INDEX idx_agent_token_user ON agent_token (user_id, id);
CREATE INDEX idx_agent_token_revoked_by ON agent_token (revoked_by);

CREATE TABLE agent_token_project (
    token_id BIGINT NOT NULL REFERENCES agent_token (id) ON DELETE CASCADE,
    project_id BIGINT NOT NULL REFERENCES project (id) ON DELETE CASCADE,
    PRIMARY KEY (token_id, project_id)
);
CREATE INDEX idx_agent_token_project_project ON agent_token_project (project_id);

-- The audit log forgets after a while, so the history itself says what an agent did.
ALTER TABLE flow_version
    ADD COLUMN modified_by_agent_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT,
    -- Stays when a person saves the version afterwards.
    ADD COLUMN last_agent_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_flow_version_agent
        CHECK (modified_by_agent_id IS NULL OR modified_by_agent_id IS NOT DISTINCT FROM last_agent_id);
CREATE INDEX idx_flow_version_last_agent ON flow_version (last_agent_id);
CREATE INDEX idx_flow_version_modified_by_agent ON flow_version (modified_by_agent_id);

ALTER TABLE flow_setting
    ADD COLUMN published_by_agent_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT,
    ADD COLUMN modified_by_agent_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT;
CREATE INDEX idx_flow_setting_published_by_agent ON flow_setting (published_by_agent_id);
CREATE INDEX idx_flow_setting_modified_by_agent ON flow_setting (modified_by_agent_id);

ALTER TABLE flow_publication
    ADD COLUMN published_by_agent_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT;
CREATE INDEX idx_flow_publication_published_by_agent ON flow_publication (published_by_agent_id);

ALTER TABLE audit_event
    ADD COLUMN agent_token_id BIGINT REFERENCES agent_token (id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_audit_event_agent CHECK ((actor_type = 'AGENT') = (agent_token_id IS NOT NULL));
CREATE INDEX idx_audit_event_agent_token ON audit_event (agent_token_id, id);
