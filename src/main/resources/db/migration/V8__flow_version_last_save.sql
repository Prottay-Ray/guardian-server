-- These two columns say which editing session wrote the version last, and at which edit revision of the session.
-- They are part of the version, so that one statement writes both and a repeated save can be recognised.
ALTER TABLE flow_version RENAME COLUMN editor_session_id TO saved_by_session_id;
ALTER TABLE flow_version RENAME COLUMN editor_revision TO saved_edit_revision;
ALTER TABLE flow_version RENAME CONSTRAINT flow_version_editor_session_id_key TO flow_version_saved_by_session_id_key;
ALTER TABLE flow_version RENAME CONSTRAINT flow_version_editor_revision_check TO flow_version_saved_edit_revision_check;
ALTER TABLE flow_version ADD CONSTRAINT flow_version_last_save_check
    CHECK (num_nonnulls(saved_by_session_id, saved_edit_revision) IN (0, 2));
