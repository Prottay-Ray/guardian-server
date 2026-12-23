CREATE TYPE user_role AS ENUM ('ADMIN', 'EDITOR', 'VIEWER');
CREATE TYPE user_status AS ENUM ('INVITED', 'ACTIVE', 'INACTIVE');
CREATE TYPE entity_status AS ENUM ('ACTIVE', 'INACTIVE');
CREATE TYPE credential_type AS ENUM ('HMAC', 'API_KEY');
CREATE TYPE credential_status AS ENUM ('ACTIVE', 'RETIRING', 'REVOKED');
CREATE TYPE flow_version_status AS ENUM ('DRAFT', 'FINALIZED');
CREATE TYPE enforcement_mode AS ENUM ('DISABLED', 'MONITOR', 'ENFORCE');
CREATE TYPE stage_type AS ENUM ('API');
CREATE TYPE context_storage_policy AS ENUM ('CLIENT', 'SERVER');
CREATE TYPE flow_resolution_policy AS ENUM (
    'INITIALIZE', 'COOKIE_ONLY', 'IDENTIFIER_ONLY', 'COOKIE_OR_IDENTIFIER'
);

CREATE TABLE app_user (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email VARCHAR(320) NOT NULL
        CHECK (length(trim(email)) > 0 AND email = trim(email)),
    display_name VARCHAR(128) NOT NULL CHECK (length(trim(display_name)) > 0),
    password_hash VARCHAR(512) CHECK (length(trim(password_hash)) > 0),
    role user_role NOT NULL,
    status user_status NOT NULL DEFAULT 'INVITED',
    authentication_version BIGINT NOT NULL DEFAULT 0
        CHECK (authentication_version >= 0),
    last_login_at TIMESTAMPTZ,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (status <> 'INVITED' OR password_hash IS NULL),
    CHECK (status <> 'ACTIVE' OR password_hash IS NOT NULL)
);
CREATE UNIQUE INDEX uk_app_user_email ON app_user (lower(email));

CREATE TABLE service (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(128) NOT NULL UNIQUE CHECK (name ~ '^[a-z0-9][a-z0-9._-]*$'),
    description TEXT,
    status entity_status NOT NULL DEFAULT 'ACTIVE',
    credential_rotation_grace_period_ms BIGINT NOT NULL
        CHECK (credential_rotation_grace_period_ms >= 0),
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE service_credential (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    service_id BIGINT NOT NULL REFERENCES service(id) ON DELETE RESTRICT,
    type credential_type NOT NULL,
    secret_reference VARCHAR(1024) UNIQUE CHECK (length(trim(secret_reference)) > 0),
    secret_ciphertext TEXT CHECK (length(trim(secret_ciphertext)) > 0),
    secret_hash VARCHAR(64) CHECK (secret_hash ~ '^[0-9a-f]{64}$'),
    status credential_status NOT NULL DEFAULT 'ACTIVE',
    valid_from TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    revoked_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (expires_at >= valid_from),
    CHECK (revoked_at >= created_at),
    CHECK (
        (type = 'HMAC' AND num_nonnulls(secret_reference, secret_ciphertext) = 1 AND secret_hash IS NULL)
        OR (type = 'API_KEY' AND num_nonnulls(secret_reference, secret_ciphertext) = 0 AND secret_hash IS NOT NULL)
    ),
    CHECK (status <> 'RETIRING' OR expires_at IS NOT NULL),
    CHECK (
        (status = 'REVOKED' AND revoked_at IS NOT NULL)
        OR (status <> 'REVOKED' AND revoked_at IS NULL AND revoked_by IS NULL)
    )
);
CREATE UNIQUE INDEX uk_service_active_credential
    ON service_credential(service_id, type) WHERE status = 'ACTIVE';
CREATE INDEX idx_service_credential_lookup
    ON service_credential(service_id, type, status);

CREATE TABLE flow (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(128) NOT NULL CHECK (length(trim(name)) > 0),
    description TEXT,
    status entity_status NOT NULL DEFAULT 'ACTIVE',
    published_version_id BIGINT,
    published_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    published_at TIMESTAMPTZ,
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (
        (published_version_id IS NULL AND published_at IS NULL AND published_by IS NULL)
        OR
        (published_version_id IS NOT NULL AND published_at IS NOT NULL AND published_by IS NOT NULL)
    )
);

CREATE TABLE flow_version (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    flow_id BIGINT NOT NULL REFERENCES flow(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL CHECK (version > 0),
    revision BIGINT NOT NULL DEFAULT 0 CHECK (revision >= 0),
    context_propagation_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    enforcement_mode enforcement_mode NOT NULL DEFAULT 'MONITOR',
    status flow_version_status NOT NULL DEFAULT 'DRAFT',
    editor_session_id UUID UNIQUE,
    editor_revision BIGINT CHECK (editor_revision >= 0),
    created_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    modified_by BIGINT REFERENCES app_user(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (flow_id, version),
    UNIQUE (flow_id, id),
    CHECK (
        status = 'DRAFT' OR context_propagation_enabled OR enforcement_mode <> 'DISABLED'
    )
);

ALTER TABLE flow ADD CONSTRAINT fk_flow_published_version
    FOREIGN KEY (id, published_version_id)
    REFERENCES flow_version(flow_id, id) ON DELETE RESTRICT;

CREATE TABLE flow_publication (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    flow_id BIGINT NOT NULL REFERENCES flow(id) ON DELETE RESTRICT,
    flow_version_id BIGINT NOT NULL,
    previous_version_id BIGINT,
    published_by BIGINT NOT NULL REFERENCES app_user(id) ON DELETE RESTRICT,
    published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (flow_id, flow_version_id)
        REFERENCES flow_version(flow_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (flow_id, previous_version_id)
        REFERENCES flow_version(flow_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_flow_publication_flow ON flow_publication(flow_id, id);
CREATE INDEX idx_flow_publication_version ON flow_publication(flow_version_id);

CREATE TABLE stage (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stage_key UUID NOT NULL DEFAULT gen_random_uuid(),
    flow_version_id BIGINT NOT NULL REFERENCES flow_version(id) ON DELETE CASCADE,
    service_id BIGINT NOT NULL REFERENCES service(id) ON DELETE RESTRICT,
    name VARCHAR(128) NOT NULL CHECK (length(trim(name)) > 0),
    type stage_type NOT NULL DEFAULT 'API',
    context_storage_policy context_storage_policy,
    ttl_ms BIGINT CHECK (ttl_ms > 0),
    context_whitelist TEXT[],
    position_x DOUBLE PRECISION NOT NULL DEFAULT 0,
    position_y DOUBLE PRECISION NOT NULL DEFAULT 0,
    UNIQUE (flow_version_id, stage_key),
    UNIQUE (flow_version_id, id),
    CHECK (
        CASE
            WHEN context_whitelist IS NULL OR cardinality(context_whitelist) = 0 THEN TRUE
            WHEN array_ndims(context_whitelist) = 1
                THEN array_position(context_whitelist, NULL) IS NULL
            ELSE FALSE
        END
    )
);
CREATE INDEX idx_stage_service ON stage(service_id);

CREATE TABLE stage_identifier (
    stage_id BIGINT PRIMARY KEY REFERENCES stage(id) ON DELETE CASCADE,
    request_matcher TEXT NOT NULL CHECK (length(trim(request_matcher)) > 0),
    resolution_policy flow_resolution_policy NOT NULL,
    lookup_params TEXT CHECK (length(trim(lookup_params)) > 0),
    index_params TEXT CHECK (length(trim(index_params)) > 0),
    CHECK (resolution_policy IN ('IDENTIFIER_ONLY', 'COOKIE_OR_IDENTIFIER') OR lookup_params IS NULL)
);

CREATE TABLE stage_validator (
    stage_id BIGINT PRIMARY KEY REFERENCES stage(id) ON DELETE CASCADE,
    delay_min_ms BIGINT NOT NULL DEFAULT 0 CHECK (delay_min_ms >= 0),
    delay_max_ms BIGINT CHECK (delay_max_ms >= delay_min_ms),
    repeat_min INTEGER NOT NULL DEFAULT 1 CHECK (repeat_min >= 1),
    repeat_max INTEGER DEFAULT 1 CHECK (repeat_max >= repeat_min),
    request_validator TEXT CHECK (length(trim(request_validator)) > 0),
    response_validator TEXT CHECK (length(trim(response_validator)) > 0)
);

CREATE TABLE stage_connector (
    from_stage_id BIGINT NOT NULL,
    to_stage_id BIGINT NOT NULL,
    flow_version_id BIGINT NOT NULL REFERENCES flow_version(id) ON DELETE CASCADE,
    PRIMARY KEY (from_stage_id, to_stage_id),
    FOREIGN KEY (flow_version_id, from_stage_id)
        REFERENCES stage(flow_version_id, id) ON DELETE CASCADE,
    FOREIGN KEY (flow_version_id, to_stage_id)
        REFERENCES stage(flow_version_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_stage_connector_source ON stage_connector(flow_version_id, from_stage_id);
CREATE INDEX idx_stage_connector_destination ON stage_connector(flow_version_id, to_stage_id);
