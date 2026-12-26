-- An environment where only managers and administrators change something. Production always is one, whatever is stored
-- here, because the previous release does not know the column.
ALTER TABLE environment ADD COLUMN protected BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE environment
    ADD CONSTRAINT environment_development_is_open CHECK (type <> 'DEVELOPMENT' OR NOT protected) NOT VALID;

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
    ) THEN
        RAISE EXCEPTION 'A setting is for the whole environment or for audiences, not for both'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
