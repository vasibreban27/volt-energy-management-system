CREATE TABLE account_deletions (
    user_id UUID PRIMARY KEY,
    step VARCHAR(30) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    last_error VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_account_deletion_step CHECK (step IN ('DEVICES', 'PROFILE', 'CREDENTIALS', 'COMPLETED'))
);

CREATE INDEX idx_account_deletions_due ON account_deletions (next_attempt_at)
    WHERE step <> 'COMPLETED';
