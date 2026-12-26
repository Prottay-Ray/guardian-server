-- TRUNCATE fires no trigger for rows, so it could empty finalized versions and the history.
CREATE FUNCTION refuse_truncate() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The table % keeps finalized versions or the history, so it is never emptied', TG_TABLE_NAME
        USING ERRCODE = 'check_violation';
END
$$;
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON flow_version
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON stage
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON stage_connector
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON stage_identifier
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON stage_validator
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();
CREATE TRIGGER refuse_truncate BEFORE TRUNCATE ON flow_publication
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_truncate();

-- An archived flow is off everywhere. The server and the previous release both check it first.
CREATE FUNCTION check_archived_flow_is_off() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM flow f JOIN flow_setting s ON s.flow_id = f.id
        WHERE f.id = (CASE TG_TABLE_NAME WHEN 'flow' THEN to_jsonb(NEW) ->> 'id' ELSE to_jsonb(NEW) ->> 'flow_id' END)::bigint
            AND f.status = 'ARCHIVED' AND s.enabled
    ) THEN
        RAISE EXCEPTION 'An archived flow cannot be switched on' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER check_archived_flow_is_off AFTER UPDATE ON flow
    FOR EACH ROW WHEN (NEW.status = 'ARCHIVED') EXECUTE FUNCTION check_archived_flow_is_off();
CREATE TRIGGER check_archived_flow_is_off AFTER INSERT OR UPDATE ON flow_setting
    FOR EACH ROW WHEN (NEW.enabled) EXECUTE FUNCTION check_archived_flow_is_off();
