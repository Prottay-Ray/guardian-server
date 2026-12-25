-- Which part of Guardian acted when no person did. Entries from before have none, and neither do those that an earlier
-- release writes while both run.
ALTER TABLE audit_event ADD COLUMN system_part VARCHAR(32);
ALTER TABLE audit_event ADD CONSTRAINT audit_event_system_part_check
    CHECK (system_part IS NULL OR actor_type = 'SYSTEM') NOT VALID;
