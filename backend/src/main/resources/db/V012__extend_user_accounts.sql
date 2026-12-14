ALTER TABLE users
    ADD COLUMN archived_at TIMESTAMPTZ,
    ADD COLUMN last_login_at TIMESTAMPTZ,
    ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE users
    ADD COLUMN account_status VARCHAR(20)
        GENERATED ALWAYS AS (
            CASE
                WHEN archived_at IS NOT NULL THEN 'ARCHIVED'
                WHEN is_active THEN 'ACTIVE'
                ELSE 'SUSPENDED'
            END
        ) STORED NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT users_auth_version_check
        CHECK (auth_version >= 0);

ALTER TABLE users
    ADD CONSTRAINT users_archive_state_check
        CHECK (
            archived_at IS NULL
            OR (
                is_active = FALSE
                AND role = 'COURIER'
            )
        );

CREATE INDEX idx_users_role_account_status
    ON users (role, account_status);