-- Nobody would ever receive a setting without an audience. The check runs when the transaction commits, because the
-- setting is always added before its audiences.
CREATE FUNCTION require_setting_audience(checked_id BIGINT) RETURNS VOID LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM flow_setting WHERE id = checked_id)
        AND NOT EXISTS (SELECT 1 FROM flow_setting_audience WHERE setting_id = checked_id) THEN
        RAISE EXCEPTION 'Setting % is for nobody', checked_id USING ERRCODE = 'check_violation';
    END IF;
END
$$;

CREATE FUNCTION check_setting_has_audience() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    PERFORM require_setting_audience(NEW.id);
    RETURN NULL;
END
$$;
CREATE CONSTRAINT TRIGGER check_setting_has_audience AFTER INSERT ON flow_setting
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_setting_has_audience();

CREATE FUNCTION check_setting_keeps_audience() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    PERFORM require_setting_audience(OLD.setting_id);
    RETURN NULL;
END
$$;
CREATE CONSTRAINT TRIGGER check_setting_keeps_audience AFTER UPDATE OR DELETE ON flow_setting_audience
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_setting_keeps_audience();
