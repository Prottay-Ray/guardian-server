CREATE TYPE flow_status AS ENUM ('ACTIVE', 'ARCHIVED');

-- One setting of a flow in an environment. Without audiences it applies to the whole environment.
CREATE TABLE flow_environment (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    flow_id BIGINT NOT NULL REFERENCES flow(id) ON DELETE RESTRICT,
    environment_id BIGINT NOT NULL REFERENCES environment(id) ON DELETE RESTRICT,
    audience_ids VARCHAR(128)[] NOT NULL DEFAULT '{}' CHECK (array_position(audience_ids, NULL) IS NULL),
    flow_version_id BIGINT NOT NULL,
    enforcement_mode enforcement_mode NOT NULL,
    enabled BOOLEAN NOT NULL,
    revision BIGINT NOT NULL DEFAULT 0 CHECK (revision >= 0),
    published_by BIGINT NOT NULL REFERENCES app_user(id) ON DELETE RESTRICT,
    published_at TIMESTAMPTZ NOT NULL,
    modified_by BIGINT NOT NULL REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY (flow_id, flow_version_id) REFERENCES flow_version(flow_id, id) ON DELETE RESTRICT
);
CREATE UNIQUE INDEX uk_flow_environment_whole
    ON flow_environment(flow_id, environment_id) WHERE audience_ids = '{}';
CREATE INDEX idx_flow_environment_flow ON flow_environment(flow_id, environment_id);
CREATE INDEX idx_flow_environment_environment ON flow_environment(environment_id);

-- Everything published so far goes to Development, so nothing becomes live in Production by accident.
INSERT INTO flow_environment (
    flow_id, environment_id, flow_version_id, enforcement_mode, enabled,
    published_by, published_at, modified_by, modified_at)
SELECT f.id, e.id, v.id, v.enforcement_mode, f.status = 'ACTIVE',
    f.published_by, f.published_at, f.published_by, f.published_at
FROM flow f
JOIN flow_version v ON v.id = f.published_version_id
JOIN environment e ON e.type = 'DEVELOPMENT';

-- The columns without prefix hold the state after the change, and are null when the setting was removed.
ALTER TABLE flow_publication
    ADD COLUMN environment_id BIGINT REFERENCES environment(id) ON DELETE RESTRICT,
    ADD COLUMN audience_ids VARCHAR(128)[],
    ADD COLUMN enforcement_mode enforcement_mode,
    ADD COLUMN enabled BOOLEAN,
    ADD COLUMN previous_audience_ids VARCHAR(128)[],
    ADD COLUMN previous_enforcement_mode enforcement_mode,
    ADD COLUMN previous_enabled BOOLEAN,
    ADD COLUMN comment TEXT,
    ALTER COLUMN flow_version_id DROP NOT NULL;
UPDATE flow_publication p
SET environment_id = (SELECT id FROM environment WHERE type = 'DEVELOPMENT'),
    audience_ids = '{}',
    enforcement_mode = (SELECT enforcement_mode FROM flow_version WHERE id = p.flow_version_id),
    enabled = TRUE,
    previous_audience_ids = CASE WHEN p.previous_version_id IS NOT NULL THEN '{}'::VARCHAR(128)[] END,
    previous_enforcement_mode = (SELECT enforcement_mode FROM flow_version WHERE id = p.previous_version_id),
    previous_enabled = CASE WHEN p.previous_version_id IS NOT NULL THEN TRUE END;
ALTER TABLE flow_publication
    ALTER COLUMN environment_id SET NOT NULL,
    ADD CHECK (num_nonnulls(flow_version_id, audience_ids, enforcement_mode, enabled) IN (0, 4)),
    ADD CHECK (num_nonnulls(
        previous_version_id, previous_audience_ids, previous_enforcement_mode, previous_enabled) IN (0, 4)),
    ADD CHECK (num_nonnulls(flow_version_id, previous_version_id) > 0);
CREATE INDEX idx_flow_publication_environment ON flow_publication(environment_id, flow_version_id);

ALTER TABLE flow
    DROP CONSTRAINT fk_flow_published_version,
    DROP COLUMN published_version_id,
    DROP COLUMN published_by,
    DROP COLUMN published_at,
    ALTER COLUMN status DROP DEFAULT,
    ALTER COLUMN status TYPE flow_status USING 'ACTIVE'::flow_status,
    ALTER COLUMN status SET DEFAULT 'ACTIVE';

ALTER TABLE flow_version DROP COLUMN enforcement_mode;
