-- Accounts are never deleted, so nothing ever looks for the tokens that somebody revoked.
-- Safe for the previous release: it has no query for them either.
DROP INDEX idx_agent_token_revoked_by;
