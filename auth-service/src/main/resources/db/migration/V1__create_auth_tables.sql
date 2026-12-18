CREATE TABLE auth_accounts
(
    id             UUID PRIMARY KEY,
    user_id        UUID        NOT NULL,
    password_hash  VARCHAR(255),
    google_subject VARCHAR(255),
    enabled        BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_auth_accounts_user_id
        UNIQUE (user_id),

    CONSTRAINT uk_auth_accounts_google_subject
        UNIQUE (google_subject),

    CONSTRAINT chk_auth_accounts_login_method
        CHECK (
            password_hash IS NOT NULL OR google_subject IS NOT NULL
            ),

    CONSTRAINT chk_auth_accounts_password_not_blank
        CHECK (
            password_hash IS NULL OR LENGTH(TRIM(password_hash)) > 0
            ),

    CONSTRAINT chk_auth_accounts_google_subject_not_blank
        CHECK (
            google_subject IS NULL OR LENGTH(TRIM(google_subject)) > 0
            )
);

CREATE TABLE refresh_tokens
(
    id         UUID PRIMARY KEY,
    account_id UUID        NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    family_id  UUID        NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_refresh_tokens_account
        FOREIGN KEY (account_id)
            REFERENCES auth_accounts (id)
            ON DELETE CASCADE,

    CONSTRAINT uk_refresh_tokens_token_hash
        UNIQUE (token_hash),

    CONSTRAINT chk_refresh_tokens_expiration
        CHECK (expires_at > created_at),

    CONSTRAINT chk_refresh_tokens_revocation
        CHECK (
            revoked_at IS NULL OR revoked_at >= created_at
            )
);

CREATE INDEX idx_refresh_tokens_account_id
    ON refresh_tokens (account_id);

CREATE INDEX idx_refresh_tokens_family_id
    ON refresh_tokens (family_id);

CREATE INDEX idx_refresh_tokens_expires_at
    ON refresh_tokens (expires_at);