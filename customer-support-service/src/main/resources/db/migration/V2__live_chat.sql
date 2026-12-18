CREATE TABLE chat_conversations (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE chat_messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES chat_conversations(id),
    sender_id UUID NOT NULL,
    sender_role VARCHAR(10) NOT NULL CHECK (sender_role IN ('CLIENT', 'ADMIN')),
    client_message_id UUID NOT NULL,
    body VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chat_message_idempotency UNIQUE (sender_id, client_message_id)
);
CREATE INDEX chat_messages_conversation_created ON chat_messages (conversation_id, created_at, id);
CREATE INDEX chat_conversations_updated ON chat_conversations (updated_at DESC);
