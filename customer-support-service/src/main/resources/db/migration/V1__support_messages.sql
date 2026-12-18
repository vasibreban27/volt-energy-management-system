CREATE TABLE support_messages (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    question VARCHAR(1000) NOT NULL,
    answer VARCHAR(3000),
    source VARCHAR(20),
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    answered_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    CONSTRAINT support_status_valid CHECK (status IN ('PENDING', 'ANSWERED')),
    CONSTRAINT support_source_valid CHECK (source IS NULL OR source IN ('RULE', 'AI', 'UNAVAILABLE'))
);
CREATE INDEX support_messages_user_created ON support_messages (user_id, created_at DESC);
CREATE INDEX support_messages_pending ON support_messages (created_at) WHERE status = 'PENDING';
CREATE INDEX support_messages_unpublished ON support_messages (answered_at) WHERE status = 'ANSWERED' AND source <> 'RULE' AND published_at IS NULL;
