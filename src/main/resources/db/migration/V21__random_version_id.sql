-- How SDKs and runs name a version. The numbers of a sequence start again when a database is restored, so an old run
-- could otherwise belong to a version that did not exist when it started. The default also fills the rows that the
-- previous release writes, and it does not count as a change of finalized versions.
ALTER TABLE flow_version ADD COLUMN random_id UUID NOT NULL DEFAULT gen_random_uuid();
-- Safe for the previous release: it does not know the column, and the default gives every row another value.
CREATE UNIQUE INDEX uk_flow_version_random_id ON flow_version (random_id);

-- The delivery starts with the versions that a service is part of.
CREATE INDEX idx_stage_service_version ON stage (service_id, flow_version_id);
CREATE INDEX idx_flow_version_delivery_version ON flow_version_delivery (flow_version_id, environment_id);
