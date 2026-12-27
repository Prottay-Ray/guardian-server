-- A version starts when all connected instances have it, and no longer at a fixed time. A setting without started_at
-- waits. Then flow_setting_audience says what its audiences start new runs with until the start.
ALTER TABLE flow_setting
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN waiting_since TIMESTAMPTZ,
    ADD COLUMN waiting_publication_id BIGINT REFERENCES flow_publication (id) ON DELETE RESTRICT;
ALTER TABLE flow_setting_audience
    ADD COLUMN previous_enforcement_mode enforcement_mode,
    ADD COLUMN fallback_version_id BIGINT;

-- A setting starts as a whole. So it still waits when one of its audiences does.
UPDATE flow_setting s
SET started_at = CASE WHEN latest.effective_at <= now() THEN latest.effective_at END,
    waiting_since = s.published_at
FROM (SELECT setting_id, max(effective_at) AS effective_at FROM flow_setting_audience GROUP BY setting_id) latest
WHERE latest.setting_id = s.id;

-- An audience of such a setting can already use the version. Until now, a mode always applied at once.
UPDATE flow_setting_audience a
SET previous_version_id = CASE WHEN a.effective_at <= now() THEN s.flow_version_id ELSE a.previous_version_id END,
    fallback_version_id = CASE WHEN a.effective_at <= now() THEN a.previous_version_id END,
    previous_enforcement_mode =
        CASE WHEN a.effective_at <= now() OR a.previous_version_id IS NOT NULL THEN s.enforcement_mode END
FROM flow_setting s
WHERE s.id = a.setting_id AND s.started_at IS NULL;

-- The change that a cancellation takes back: the last one that led to this version, or to these audiences.
UPDATE flow_setting s
SET waiting_publication_id = (
    SELECT p.id FROM flow_publication p
    WHERE p.flow_id = s.flow_id AND p.setting_id = s.id
    ORDER BY (p.previous_version_id IS DISTINCT FROM p.flow_version_id) DESC, p.id DESC
    LIMIT 1)
WHERE s.started_at IS NULL;
-- A table cannot change while a check of its rows is still open.
SET CONSTRAINTS ALL IMMEDIATE;

-- Safe for the previous release: there is none.
ALTER TABLE flow_setting ALTER COLUMN waiting_since SET NOT NULL;
-- Safe for the previous release: there is none.
ALTER TABLE flow_setting_audience DROP COLUMN effective_at;
ALTER TABLE flow_setting_audience
    ADD CONSTRAINT flow_setting_audience_fallback_fkey FOREIGN KEY (flow_id, fallback_version_id)
        REFERENCES flow_version (flow_id, id) ON DELETE RESTRICT NOT VALID;
ALTER TABLE flow_setting_audience
    ADD CONSTRAINT flow_setting_audience_previous_check CHECK (
        previous_version_id IS NOT NULL OR num_nonnulls(previous_enforcement_mode, fallback_version_id) = 0) NOT VALID;

-- Guardian looks for them every few seconds. There are nearly always none.
CREATE INDEX idx_flow_setting_waiting ON flow_setting (id) WHERE started_at IS NULL;

-- How long a run of a version can last. Without a value, it is the longest time that any run can last.
ALTER TABLE flow_version ADD COLUMN longest_run_ms BIGINT;
ALTER TABLE flow_version ADD CONSTRAINT flow_version_longest_run_ms_check
    CHECK (longest_run_ms BETWEEN 0 AND 2592000000) NOT VALID;

-- As LongestRun in the server calculates it: the longest way through the stages, each with its TTL times its
-- repetitions. When the way still gets longer after as many steps as there are stages, it has a loop.
CREATE FUNCTION longest_run_ms_of(version_id BIGINT) RETURNS BIGINT LANGUAGE plpgsql AS $$
DECLARE
    longest CONSTANT NUMERIC := 2592000000;
    stays JSONB;
    ways JSONB;
    longer JSONB;
BEGIN
    SELECT coalesce(jsonb_object_agg(s.id, least(longest, CASE
        WHEN s.ttl_ms IS NULL AND EXISTS (SELECT 1 FROM stage_connector c WHERE c.from_stage_id = s.id) THEN longest
        WHEN s.ttl_ms IS NULL THEN 0
        WHEN NOT EXISTS (SELECT 1 FROM stage_connector c WHERE c.from_stage_id = s.id AND c.to_stage_id = s.id)
            THEN s.ttl_ms
        WHEN v.stage_id IS NULL THEN s.ttl_ms
        ELSE coalesce(s.ttl_ms::NUMERIC * v.repeat_max, longest)
    END)), '{}')
    INTO stays
    FROM stage s LEFT JOIN stage_validator v ON v.stage_id = s.id
    WHERE s.flow_version_id = version_id;
    ways := stays;
    FOR step IN 0..(SELECT count(*) FROM stage WHERE flow_version_id = version_id) LOOP
        SELECT coalesce(jsonb_object_agg(s.key, least(longest, s.value::NUMERIC + coalesce((
            SELECT max((ways ->> c.to_stage_id::TEXT)::NUMERIC) FROM stage_connector c
            WHERE c.from_stage_id = s.key::BIGINT AND c.to_stage_id <> c.from_stage_id), 0))), '{}')
        INTO longer
        FROM jsonb_each_text(stays) s;
        IF longer = ways THEN
            RETURN (SELECT coalesce(max(value::NUMERIC), 0) FROM jsonb_each_text(ways));
        END IF;
        ways := longer;
    END LOOP;
    RETURN longest;
END
$$;
-- A finalized version never changes. This only adds what follows from its stages.
ALTER TABLE flow_version DISABLE TRIGGER protect_finalized_version;
UPDATE flow_version SET longest_run_ms = longest_run_ms_of(id) WHERE status = 'FINALIZED';
ALTER TABLE flow_version ENABLE TRIGGER protect_finalized_version;
-- Safe for the previous release: only this migration used it.
DROP FUNCTION longest_run_ms_of(BIGINT);

-- Until when services can load a version that new runs no longer use: as long as its runs can last, and a day more,
-- because an instance without a connection goes on starting runs with it.
ALTER TABLE flow_version_delivery ADD COLUMN kept_until TIMESTAMPTZ;
UPDATE flow_version_delivery d
SET kept_until = d.last_used_at + coalesce(v.longest_run_ms, 2592000000) * interval '1 ms' + interval '1 day'
FROM flow_version v
WHERE v.id = d.flow_version_id;
-- Safe for the previous release: there is none.
ALTER TABLE flow_version_delivery ALTER COLUMN kept_until SET NOT NULL;
-- Safe for the previous release: there is none.
ALTER TABLE flow_version_delivery DROP COLUMN last_used_at, DROP COLUMN delivered_since;
