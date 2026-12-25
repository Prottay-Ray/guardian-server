-- The API and the console call this a setting.
ALTER TABLE flow_environment RENAME TO flow_setting;
ALTER SEQUENCE flow_environment_id_seq RENAME TO flow_setting_id_seq;
ALTER INDEX uk_flow_environment_whole RENAME TO uk_flow_setting_whole_environment;
ALTER INDEX idx_flow_environment_flow RENAME TO idx_flow_setting_flow;
ALTER INDEX idx_flow_environment_environment RENAME TO idx_flow_setting_environment;
DO $$
DECLARE
    old_name TEXT;
BEGIN
    FOR old_name IN
        SELECT conname FROM pg_constraint
        WHERE conrelid = 'flow_setting'::regclass AND conname LIKE 'flow\_environment\_%'
    LOOP
        EXECUTE format('ALTER TABLE flow_setting RENAME CONSTRAINT %I TO %I',
            old_name, replace(old_name, 'flow_environment_', 'flow_setting_'));
    END LOOP;
END
$$;

-- Every entry of the history names its setting. This is not a foreign key, because a setting can be removed
-- while its history stays.
ALTER TABLE flow_publication ADD COLUMN setting_id BIGINT;

-- The audiences of the settings of a flow in an environment never overlap. So the state before a change belongs to
-- the setting that got the same audiences last. The negative ID of its first entry stands for the setting at first.
DO $$
DECLARE
    entry flow_publication;
    known_setting_id BIGINT;
BEGIN
    FOR entry IN SELECT * FROM flow_publication ORDER BY id LOOP
        SELECT p.setting_id INTO known_setting_id
        FROM flow_publication p
        WHERE p.flow_id = entry.flow_id
          AND p.environment_id = entry.environment_id
          AND p.id < entry.id
          AND p.audience_ids = entry.previous_audience_ids
        ORDER BY p.id DESC
        LIMIT 1;
        UPDATE flow_publication SET setting_id = coalesce(known_setting_id, -entry.id) WHERE id = entry.id;
    END LOOP;
END
$$;

UPDATE flow_publication p
SET setting_id = s.id
FROM flow_setting s
CROSS JOIN LATERAL (
    SELECT l.setting_id
    FROM flow_publication l
    WHERE l.flow_id = s.flow_id AND l.environment_id = s.environment_id AND l.audience_ids = s.audience_ids
    ORDER BY l.id DESC
    LIMIT 1
) latest
WHERE p.setting_id = latest.setting_id;

-- Settings that were removed get an ID that no other setting has or will have.
WITH removed AS (
    SELECT setting_id, nextval('flow_setting_id_seq') AS id
    FROM (SELECT DISTINCT setting_id FROM flow_publication WHERE setting_id < 0) entries
)
UPDATE flow_publication p SET setting_id = removed.id FROM removed WHERE p.setting_id = removed.setting_id;

ALTER TABLE flow_publication ALTER COLUMN setting_id SET NOT NULL;
