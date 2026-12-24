CREATE TYPE access_level AS ENUM ('VIEWER', 'EDITOR', 'MANAGER');

CREATE TABLE project_member (
    project_id BIGINT NOT NULL REFERENCES project(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    access_level access_level NOT NULL,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (project_id, user_id)
);
CREATE INDEX idx_project_member_user ON project_member(user_id);

CREATE TABLE flow_member (
    flow_id BIGINT NOT NULL REFERENCES flow(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    access_level access_level NOT NULL,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (flow_id, user_id)
);
CREATE INDEX idx_flow_member_user ON flow_member(user_id);

-- Editors and viewers keep their level in the project that holds every existing flow.
INSERT INTO project_member (project_id, user_id, access_level)
SELECT p.id, u.id, u.role::text::access_level
FROM project p CROSS JOIN app_user u
WHERE u.role <> 'ADMIN';

-- Sessions remember the role, so those of changed accounts end.
UPDATE app_user SET authentication_version = authentication_version + 1 WHERE role <> 'ADMIN';
ALTER TYPE user_role RENAME TO user_role_v1;
CREATE TYPE user_role AS ENUM ('ADMIN', 'MEMBER');
ALTER TABLE app_user ALTER COLUMN role TYPE user_role
    USING (CASE WHEN role = 'ADMIN' THEN 'ADMIN' ELSE 'MEMBER' END)::user_role;
DROP TYPE user_role_v1;
