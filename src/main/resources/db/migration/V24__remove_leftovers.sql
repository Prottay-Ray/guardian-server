-- Takes away names that nobody needs any more. There is no release yet, so no previous one runs on this schema. After
-- the first release, a migration like this one would stop the instances that still run during an update.

-- A flow in this mode still runs and passes values on. DISABLED sounded like a flow that is off. This renames the mode
-- in every row at once, also in the history of publications, which never changes otherwise.
-- Safe for the previous release: there is none.
ALTER TYPE enforcement_mode RENAME VALUE 'DISABLED' TO 'CONTEXT_ONLY';

-- modified_by_agent_id says whether an agent saved the version last. The constraint and the index on this column go too.
-- Safe for the previous release: there is none.
ALTER TABLE flow_version DROP COLUMN last_agent_id;

-- Every stage is a request, so the type only ever had one value.
-- Safe for the previous release: there is none.
ALTER TABLE stage DROP COLUMN type;
-- Safe for the previous release: there is none.
DROP TYPE stage_type;

-- idx_stage_service_version starts with the same column.
DROP INDEX idx_stage_service;
