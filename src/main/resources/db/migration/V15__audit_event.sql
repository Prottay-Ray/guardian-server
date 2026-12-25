-- Who did what, when and from where. Entries are written in the transaction of the change.
-- AGENT is for what a coding agent does with the rights of a person, who is the actor then. Nobody is known when a
-- sign-in fails.
CREATE TYPE audit_actor AS ENUM ('PERSON', 'AGENT', 'SYSTEM', 'UNKNOWN');
CREATE TABLE audit_event (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    action VARCHAR(64) NOT NULL,
    actor_type audit_actor NOT NULL,
    actor_id BIGINT REFERENCES app_user (id) ON DELETE RESTRICT,
    address INET,
    request_id VARCHAR(128),
    -- Not a foreign key, because the entry stays when the object is deleted.
    object_type VARCHAR(32) NOT NULL,
    object_id BIGINT,
    affected_user_id BIGINT REFERENCES app_user (id) ON DELETE RESTRICT,
    environment_id BIGINT,
    changes JSONB NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(changes) = 'array'),
    -- The history of publications has the details, so they are not repeated in changes.
    publication_id BIGINT REFERENCES flow_publication (id) ON DELETE RESTRICT,
    CHECK ((actor_type IN ('PERSON', 'AGENT')) = (actor_id IS NOT NULL))
);
CREATE INDEX idx_audit_event_at ON audit_event (at);
CREATE INDEX idx_audit_event_actor ON audit_event (actor_id, id);
CREATE INDEX idx_audit_event_affected_user ON audit_event (affected_user_id, id);
CREATE INDEX idx_audit_event_object ON audit_event (object_type, object_id, id);
CREATE INDEX idx_audit_event_action ON audit_event (action, id);
CREATE INDEX idx_audit_event_publication ON audit_event (publication_id);

-- Entries can only be added. remove_audit_events is the one way to remove old ones.
CREATE FUNCTION protect_audit_event() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND OLD.at < nullif(current_setting('guardian.remove_audit_before', true), '')::timestamptz THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'The audit log can only be added to' USING ERRCODE = 'check_violation';
END
$$;
CREATE TRIGGER protect_audit_event BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW EXECUTE FUNCTION protect_audit_event();
CREATE TRIGGER protect_audit_log BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION protect_audit_event();

CREATE FUNCTION remove_audit_events(before TIMESTAMPTZ) RETURNS BIGINT LANGUAGE plpgsql AS $$
DECLARE
    removed BIGINT;
BEGIN
    IF before > now() - INTERVAL '30 days' THEN
        RAISE EXCEPTION 'Entries of the last 30 days cannot be removed' USING ERRCODE = 'check_violation';
    END IF;
    PERFORM set_config('guardian.remove_audit_before', before::text, true);
    DELETE FROM audit_event WHERE at < before;
    GET DIAGNOSTICS removed = ROW_COUNT;
    PERFORM set_config('guardian.remove_audit_before', '', true);
    RETURN removed;
END
$$;
