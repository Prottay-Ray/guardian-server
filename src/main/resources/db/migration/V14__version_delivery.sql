-- Which versions an audience can load, since when, and until when new runs used them. A run ends after 30 days, so
-- nobody needs a version for longer. The empty ID stands for the whole environment, as in flow_setting_audience.
CREATE TABLE flow_version_delivery (
    flow_id BIGINT NOT NULL,
    environment_id BIGINT NOT NULL REFERENCES environment (id) ON DELETE RESTRICT,
    audience_id VARCHAR(128) NOT NULL,
    flow_version_id BIGINT NOT NULL,
    delivered_since TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (flow_id, environment_id, audience_id, flow_version_id),
    FOREIGN KEY (flow_id, flow_version_id) REFERENCES flow_version (flow_id, id) ON DELETE RESTRICT
);

-- The history does not say when a version was used last. Counting from now keeps every version long enough.
INSERT INTO flow_version_delivery (
    flow_id, environment_id, audience_id, flow_version_id, delivered_since, last_used_at)
SELECT p.flow_id, p.environment_id, audience_id, p.flow_version_id, min(p.published_at), now()
FROM flow_publication p
CROSS JOIN LATERAL unnest(CASE WHEN p.audience_ids = '{}' THEN '{""}' ELSE p.audience_ids END) audience_id
WHERE p.flow_version_id IS NOT NULL
GROUP BY p.flow_id, p.environment_id, audience_id, p.flow_version_id;
