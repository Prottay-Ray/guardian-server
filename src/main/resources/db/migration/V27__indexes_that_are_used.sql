-- Every index costs time and space with each version and publication. These ones answered no query.

-- Tokens of agents are never deleted, so nothing ever looks for what refers to them.
-- Safe for the previous release: it only needs them for speed, and has no query for them.
DROP INDEX idx_flow_setting_published_by_agent;
-- Safe for the previous release: as above.
DROP INDEX idx_flow_setting_modified_by_agent;
-- Safe for the previous release: as above.
DROP INDEX idx_flow_publication_published_by_agent;
-- Safe for the previous release: as above.
DROP INDEX idx_flow_version_modified_by_agent;

-- Safe for the previous release: the primary key begins with the stage a connector comes from.
DROP INDEX idx_stage_connector_source;
-- Safe for the previous release: the index on the flow finds the few publications of a version as fast.
DROP INDEX idx_flow_publication_version;

-- Only the names of audiences are looked for by environment, and few publications have any.
CREATE INDEX idx_flow_publication_audiences ON flow_publication (environment_id) WHERE audience_ids <> '{}';
-- Safe for the previous release: it lists the audiences a little slower.
DROP INDEX idx_flow_publication_environment;
