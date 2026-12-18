-- Display names taken from the sender's access token, so both sides of the chat
-- can tell who wrote each message. Older rows keep NULL and fall back to the role.
ALTER TABLE chat_messages ADD COLUMN sender_name VARCHAR(200);
ALTER TABLE chat_conversations ADD COLUMN client_name VARCHAR(200);
