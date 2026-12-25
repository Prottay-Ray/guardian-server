-- Rules that hold however the data is changed, also by a script or a later part of Guardian.

-- A finalized version never changes and is never deleted.
CREATE FUNCTION protect_finalized_version() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.status = 'FINALIZED' THEN
        RAISE EXCEPTION 'Flow version % is finalized, so it never changes', OLD.id USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER protect_finalized_version AFTER UPDATE OR DELETE ON flow_version
    FOR EACH ROW EXECUTE FUNCTION protect_finalized_version();

-- The lock makes a change of the graph and a simultaneous finalization wait for each other. A version that is being
-- deleted is not found, so the rows of a deleted draft can go.
CREATE FUNCTION require_draft_version(version_id BIGINT) RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    version_status flow_version_status;
BEGIN
    SELECT status INTO version_status FROM flow_version WHERE id = version_id FOR SHARE;
    IF version_status = 'FINALIZED' THEN
        RAISE EXCEPTION 'Flow version % is finalized, so its stages and connectors never change', version_id
            USING ERRCODE = 'check_violation';
    END IF;
END
$$;

CREATE FUNCTION protect_finalized_graph() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'INSERT' THEN
        PERFORM require_draft_version(OLD.flow_version_id);
    END IF;
    IF TG_OP <> 'DELETE' THEN
        PERFORM require_draft_version(NEW.flow_version_id);
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER protect_finalized_graph AFTER INSERT OR UPDATE OR DELETE ON stage
    FOR EACH ROW EXECUTE FUNCTION protect_finalized_graph();
CREATE TRIGGER protect_finalized_graph AFTER INSERT OR UPDATE OR DELETE ON stage_connector
    FOR EACH ROW EXECUTE FUNCTION protect_finalized_graph();

CREATE FUNCTION protect_finalized_stage() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'INSERT' THEN
        PERFORM require_draft_version(s.flow_version_id) FROM stage s WHERE s.id = OLD.stage_id;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        PERFORM require_draft_version(s.flow_version_id) FROM stage s WHERE s.id = NEW.stage_id;
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER protect_finalized_stage AFTER INSERT OR UPDATE OR DELETE ON stage_identifier
    FOR EACH ROW EXECUTE FUNCTION protect_finalized_stage();
CREATE TRIGGER protect_finalized_stage AFTER INSERT OR UPDATE OR DELETE ON stage_validator
    FOR EACH ROW EXECUTE FUNCTION protect_finalized_stage();

-- A setting uses a finalized version, Production has no audiences, and an audience is in one setting of a flow and
-- environment. The lock makes changes of the settings of one flow wait for each other.
CREATE FUNCTION check_flow_setting() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM flow WHERE id = NEW.flow_id FOR NO KEY UPDATE;
    IF NOT EXISTS (SELECT 1 FROM flow_version WHERE id = NEW.flow_version_id AND status = 'FINALIZED') THEN
        RAISE EXCEPTION 'A setting needs a finalized version' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.audience_ids <> '{}'
        AND EXISTS (SELECT 1 FROM environment WHERE id = NEW.environment_id AND type = 'PRODUCTION') THEN
        RAISE EXCEPTION 'Production cannot be split into audiences' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM flow_setting s
        WHERE s.flow_id = NEW.flow_id
          AND s.environment_id = NEW.environment_id
          AND s.id <> NEW.id
          AND s.audience_ids && NEW.audience_ids
    ) THEN
        RAISE EXCEPTION 'Another setting of the flow already covers some of the audiences'
            USING ERRCODE = 'unique_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER check_flow_setting AFTER INSERT OR UPDATE ON flow_setting
    FOR EACH ROW EXECUTE FUNCTION check_flow_setting();

-- The history only grows.
CREATE FUNCTION protect_history() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The history in % never changes', TG_TABLE_NAME USING ERRCODE = 'check_violation';
END
$$;
CREATE TRIGGER protect_history BEFORE UPDATE OR DELETE ON flow_publication
    FOR EACH ROW EXECUTE FUNCTION protect_history();
