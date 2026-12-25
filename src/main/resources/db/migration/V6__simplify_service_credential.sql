-- Guardian only ever issued HMAC credentials that it encrypts itself, so the type and the other ways to keep a
-- secret go. The migration fails, and changes nothing, if there is a credential that Guardian cannot have created.
ALTER TABLE service_credential
    DROP COLUMN type,
    DROP COLUMN secret_reference,
    DROP COLUMN secret_hash,
    DROP COLUMN valid_from,
    ALTER COLUMN secret_ciphertext SET NOT NULL,
    ADD CONSTRAINT service_credential_expires_at_check CHECK (expires_at >= created_at);
DROP TYPE credential_type;

CREATE UNIQUE INDEX uk_service_active_credential
    ON service_credential(service_id, environment_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_service_credential_service ON service_credential(service_id);
