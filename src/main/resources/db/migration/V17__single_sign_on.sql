-- Links accounts to the identity provider of the company. The subject identifies the person there. An email address
-- does not, because it can change and be given to somebody else.
ALTER TABLE app_user
    ADD COLUMN issuer VARCHAR(512) CHECK (length(trim(issuer)) > 0),
    ADD COLUMN subject VARCHAR(255) CHECK (length(subject) > 0),
    -- Keeps its password while single sign-on is on, for the time when the provider is down.
    ADD COLUMN emergency BOOLEAN NOT NULL DEFAULT FALSE;

-- An account with a link has no password. Otherwise somebody who left the company could still sign in with it.
ALTER TABLE app_user
    DROP CONSTRAINT app_user_check1,
    ADD CONSTRAINT ck_app_user_can_sign_in
        CHECK (status <> 'ACTIVE' OR password_hash IS NOT NULL OR subject IS NOT NULL),
    ADD CONSTRAINT ck_app_user_link CHECK ((issuer IS NULL) = (subject IS NULL)),
    ADD CONSTRAINT ck_app_user_link_without_password CHECK (subject IS NULL OR password_hash IS NULL),
    ADD CONSTRAINT ck_app_user_link_not_invited CHECK (subject IS NULL OR status <> 'INVITED'),
    ADD CONSTRAINT ck_app_user_emergency CHECK (NOT emergency OR (role = 'ADMIN' AND subject IS NULL));

CREATE UNIQUE INDEX uk_app_user_subject ON app_user (issuer, subject);
