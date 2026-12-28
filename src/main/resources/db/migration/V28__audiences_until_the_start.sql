-- When a setting for audiences becomes one for the whole environment, they go on with their version until the start. So
-- while a setting waits, it can have rows for them too, which say what they use.
CREATE OR REPLACE FUNCTION check_flow_setting_audience() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.audience_id <> ''
        AND EXISTS (
            SELECT 1 FROM environment WHERE id = NEW.environment_id AND (type = 'PRODUCTION' OR protected)
        ) THEN
        RAISE EXCEPTION 'Production cannot be split into audiences, nor can another protected environment' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM flow_setting_audience a
        WHERE a.setting_id = NEW.setting_id AND (a.audience_id = '') <> (NEW.audience_id = '')
    ) AND EXISTS (SELECT 1 FROM flow_setting WHERE id = NEW.setting_id AND started_at IS NOT NULL) THEN
        RAISE EXCEPTION 'A setting is for the whole environment or for audiences, not for both'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
