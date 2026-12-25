-- From where a service may use its credentials in an environment. Without rows, it may do so from everywhere.
-- This belongs to the service and not to a credential, so that a rotation keeps it.
CREATE TABLE service_allowed_network (
    service_id BIGINT NOT NULL REFERENCES service (id),
    environment_id BIGINT NOT NULL REFERENCES environment (id) ON DELETE CASCADE,
    network CIDR NOT NULL,
    description VARCHAR(128),
    created_by BIGINT NOT NULL REFERENCES app_user (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (service_id, environment_id, network),
    -- The server compares such an address as IPv4, so a range that is written this way would never match.
    CONSTRAINT ck_service_allowed_network_ipv4 CHECK (NOT network <<= '::ffff:0:0/96'),
    -- A range inside another one would suggest a limit that does not exist. The ranges of one number make it possible
    -- to compare the IDs without an extension.
    CONSTRAINT ex_service_allowed_network_overlap EXCLUDE USING gist (
        int8range(service_id, service_id, '[]') WITH =,
        int8range(environment_id, environment_id, '[]') WITH =,
        network inet_ops WITH &&
    )
);
CREATE INDEX idx_service_allowed_network_environment ON service_allowed_network (environment_id);
