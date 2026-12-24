CREATE TABLE project (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(128) NOT NULL CHECK (length(trim(name)) > 0),
    description TEXT,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uk_project_name ON project (lower(name));
INSERT INTO project (name) VALUES ('Main');

-- The services that the flows of a project may use.
CREATE TABLE project_service (
    project_id BIGINT NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    service_id BIGINT NOT NULL REFERENCES service(id) ON DELETE CASCADE,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (project_id, service_id)
);
CREATE INDEX idx_project_service_service ON project_service(service_id);
INSERT INTO project_service (project_id, service_id)
SELECT p.id, s.id FROM project p CROSS JOIN service s;

ALTER TABLE flow ADD COLUMN project_id BIGINT REFERENCES project(id) ON DELETE RESTRICT;
UPDATE flow SET project_id = (SELECT id FROM project);
ALTER TABLE flow ALTER COLUMN project_id SET NOT NULL;
CREATE INDEX idx_flow_project ON flow(project_id);
