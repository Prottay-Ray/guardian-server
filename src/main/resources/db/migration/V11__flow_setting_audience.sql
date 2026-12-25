-- Who a setting is for, and from when each of them starts new runs with its version. An audience that joins a setting
-- may not know the version yet, so these times differ from audience to audience.
-- The empty ID stands for the whole environment: everyone who has no setting of their own.
ALTER TABLE flow_setting ADD UNIQUE (id, flow_id, environment_id);
CREATE TABLE flow_setting_audience (
    setting_id BIGINT NOT NULL,
    flow_id BIGINT NOT NULL,
    environment_id BIGINT NOT NULL,
    audience_id VARCHAR(128) NOT NULL,
    effective_at TIMESTAMPTZ NOT NULL,
    previous_version_id BIGINT,
    PRIMARY KEY (flow_id, environment_id, audience_id),
    FOREIGN KEY (setting_id, flow_id, environment_id)
        REFERENCES flow_setting (id, flow_id, environment_id) ON DELETE CASCADE,
    FOREIGN KEY (flow_id, previous_version_id) REFERENCES flow_version (flow_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_flow_setting_audience_setting ON flow_setting_audience (setting_id);

-- The versions that run now are in use since they were published. The history knows the one before, unless the flow
-- was off.
INSERT INTO flow_setting_audience (
    setting_id, flow_id, environment_id, audience_id, effective_at, previous_version_id)
SELECT s.id, s.flow_id, s.environment_id, audience_id, s.published_at, change.previous_version_id
FROM flow_setting s
CROSS JOIN LATERAL unnest(CASE WHEN s.audience_ids = '{}' THEN '{""}' ELSE s.audience_ids END) audience_id
LEFT JOIN LATERAL (
    SELECT CASE WHEN p.previous_enabled THEN p.previous_version_id END AS previous_version_id
    FROM flow_publication p
    WHERE p.setting_id = s.id
      AND p.flow_version_id = s.flow_version_id
      AND p.previous_version_id <> p.flow_version_id
    ORDER BY p.id DESC
    LIMIT 1
) change ON true
GROUP BY s.id, audience_id, change.previous_version_id;

-- The primary key replaces the check for overlaps, and the lock that it needed.
DROP TRIGGER check_flow_setting ON flow_setting;
DROP FUNCTION check_flow_setting();
DROP INDEX uk_flow_setting_whole_environment;
ALTER TABLE flow_setting DROP COLUMN audience_ids;

CREATE FUNCTION check_flow_setting() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM flow_version WHERE id = NEW.flow_version_id AND status = 'FINALIZED') THEN
        RAISE EXCEPTION 'A setting needs a finalized version' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER check_flow_setting AFTER INSERT OR UPDATE ON flow_setting
    FOR EACH ROW EXECUTE FUNCTION check_flow_setting();

CREATE FUNCTION check_flow_setting_audience() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.audience_id <> ''
        AND EXISTS (SELECT 1 FROM environment WHERE id = NEW.environment_id AND type = 'PRODUCTION') THEN
        RAISE EXCEPTION 'Production cannot be split into audiences' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM flow_setting_audience a
        WHERE a.setting_id = NEW.setting_id AND (a.audience_id = '') <> (NEW.audience_id = '')
    ) THEN
        RAISE EXCEPTION 'A setting is for the whole environment or for audiences, not for both'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER check_flow_setting_audience AFTER INSERT OR UPDATE ON flow_setting_audience
    FOR EACH ROW EXECUTE FUNCTION check_flow_setting_audience();
