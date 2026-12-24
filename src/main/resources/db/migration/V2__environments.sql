CREATE TYPE environment_type AS ENUM ('DEVELOPMENT', 'STAGING', 'PRODUCTION');

CREATE TABLE environment (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(128) NOT NULL CHECK (length(trim(name)) > 0),
    description TEXT,
    type environment_type NOT NULL,
    status entity_status NOT NULL DEFAULT 'ACTIVE',
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (type = 'STAGING' OR status = 'ACTIVE')
);
CREATE UNIQUE INDEX uk_environment_name ON environment (lower(name));
CREATE UNIQUE INDEX uk_environment_fixed_type ON environment (type) WHERE type <> 'STAGING';

INSERT INTO environment (name, type)
VALUES ('Development', 'DEVELOPMENT'), ('Staging', 'STAGING'), ('Production', 'PRODUCTION');

-- Credentials from before environments existed go to Development, so none of them reaches Production by accident.
ALTER TABLE service_credential ADD COLUMN environment_id BIGINT REFERENCES environment(id) ON DELETE RESTRICT;
UPDATE service_credential SET environment_id = (SELECT id FROM environment WHERE type = 'DEVELOPMENT');
ALTER TABLE service_credential ALTER COLUMN environment_id SET NOT NULL;

DROP INDEX uk_service_active_credential;
CREATE UNIQUE INDEX uk_service_active_credential
    ON service_credential(service_id, environment_id, type) WHERE status = 'ACTIVE';
CREATE INDEX idx_service_credential_environment ON service_credential(environment_id);
