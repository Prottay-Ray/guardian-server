-- A coding agent can also get its token when its person agrees in the browser. Then the token is renewed every hour,
-- and all of them share this row. Every column is null for a token that somebody created in the console.
ALTER TABLE agent_token
    -- What the program calls itself. Nobody checked it, and it can be missing.
    ADD COLUMN client_name VARCHAR(128),
    -- Only the program that asked can renew the token.
    ADD COLUMN client_id_hash CHAR(64),
    ADD COLUMN access_expires_at TIMESTAMPTZ,
    -- A token for renewing has two parts. The first one stays, so a used one is recognised, and ends everything.
    ADD COLUMN refresh_family_hash CHAR(64),
    ADD COLUMN refresh_hash CHAR(64);

ALTER TABLE agent_token ADD CONSTRAINT agent_token_browser_check CHECK (
    num_nulls(client_id_hash, access_expires_at, refresh_family_hash, refresh_hash) IN (0, 4)
        AND (client_name IS NULL OR client_id_hash IS NOT NULL)
) NOT VALID;

-- Safe for the previous release: it never sets the column, so all of its values are null.
CREATE UNIQUE INDEX idx_agent_token_refresh_family ON agent_token (refresh_family_hash);

-- Guardian itself ends a token when somebody uses a stolen one. Then no person did.
-- Safe for the previous release: the new rule accepts everything that the old one did.
ALTER TABLE agent_token DROP CONSTRAINT agent_token_check1;
ALTER TABLE agent_token ADD CONSTRAINT agent_token_revoked_check
    CHECK (revoked_by IS NULL OR revoked_at IS NOT NULL) NOT VALID;
