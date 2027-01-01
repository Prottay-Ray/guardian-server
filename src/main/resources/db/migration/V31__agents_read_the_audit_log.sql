-- Nobody agreed to this for the tokens that exist, or for those that an earlier release creates.
ALTER TABLE agent_token ADD COLUMN reads_audit_log BOOLEAN NOT NULL DEFAULT false;
