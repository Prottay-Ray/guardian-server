-- The policy decides where the whole run is kept, not only its context.
ALTER TYPE context_storage_policy RENAME TO storage_policy;
ALTER TABLE stage RENAME COLUMN context_storage_policy TO storage_policy;
