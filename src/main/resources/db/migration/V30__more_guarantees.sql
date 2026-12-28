-- An instance that cannot use the version of a setting falls back to one of these, so they have to be finished too.
CREATE FUNCTION check_versions_to_fall_back_to() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM flow_version
        WHERE id IN (NEW.previous_version_id, NEW.fallback_version_id) AND status <> 'FINALIZED'
    ) THEN
        RAISE EXCEPTION 'An audience can only fall back to a finalized version' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END
$$;
CREATE TRIGGER check_versions_to_fall_back_to
    AFTER INSERT OR UPDATE OF previous_version_id, fallback_version_id ON flow_setting_audience
    FOR EACH ROW WHEN (num_nonnulls(NEW.previous_version_id, NEW.fallback_version_id) > 0)
    EXECUTE FUNCTION check_versions_to_fall_back_to();

-- Every signed request contains the name, so the instances of a renamed service would all be refused.
CREATE FUNCTION protect_service_name() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'The name of a service never changes' USING ERRCODE = 'check_violation';
END
$$;
CREATE TRIGGER protect_service_name BEFORE UPDATE ON service
    FOR EACH ROW WHEN (OLD.name IS DISTINCT FROM NEW.name)
    EXECUTE FUNCTION protect_service_name();
