-- The AI worker claims questions (PROCESSING), calls Gemini outside any transaction, and retries
-- temporary provider failures later instead of storing them as permanently unavailable.
ALTER TABLE support_messages DROP CONSTRAINT support_status_valid;
ALTER TABLE support_messages ADD CONSTRAINT support_status_valid
    CHECK (status IN ('PENDING', 'PROCESSING', 'ANSWERED'));
ALTER TABLE support_messages ADD COLUMN attempts INT NOT NULL DEFAULT 0;
ALTER TABLE support_messages ADD COLUMN next_attempt_at TIMESTAMPTZ;
ALTER TABLE support_messages ADD COLUMN claimed_at TIMESTAMPTZ;

-- Per-user limits count open and recent AI questions.
CREATE INDEX support_messages_user_open ON support_messages (user_id) WHERE status IN ('PENDING', 'PROCESSING');
