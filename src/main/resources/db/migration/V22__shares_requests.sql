-- Whether another flow of the project can allow a request for which this flow has no run. Every existing version stays
-- strict.
ALTER TABLE flow_version ADD COLUMN shares_requests BOOLEAN NOT NULL DEFAULT FALSE;
