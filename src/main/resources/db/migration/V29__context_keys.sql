-- The column has the name that the API and the console use. There is no release yet, so no previous one runs on this schema.
-- Safe for the previous release: there is none.
ALTER TABLE stage RENAME COLUMN context_whitelist TO context_keys;
-- Safe for the previous release: there is none.
ALTER TABLE stage RENAME CONSTRAINT stage_context_whitelist_check TO stage_context_keys_check;
