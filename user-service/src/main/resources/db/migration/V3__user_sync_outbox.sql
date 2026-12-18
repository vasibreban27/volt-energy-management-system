CREATE SEQUENCE user_sync_outbox_id_seq;

CREATE TABLE user_sync_outbox (
    id BIGINT PRIMARY KEY DEFAULT nextval('user_sync_outbox_id_seq'),
    payload JSONB NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_user_sync_outbox_pending ON user_sync_outbox (id)
    WHERE published_at IS NULL;

CREATE FUNCTION enqueue_user_sync() RETURNS trigger AS $$
DECLARE
    event_id BIGINT;
    changed_id UUID;
    event_type TEXT;
BEGIN
    event_id := nextval('user_sync_outbox_id_seq');
    changed_id := CASE WHEN TG_OP = 'DELETE' THEN OLD.id ELSE NEW.id END;
    event_type := CASE TG_OP
        WHEN 'INSERT' THEN 'USER_CREATED'
        WHEN 'UPDATE' THEN 'USER_UPDATED'
        ELSE 'USER_DELETED'
    END;

    INSERT INTO user_sync_outbox (id, payload) VALUES (
        event_id,
        jsonb_build_object('eventId', event_id, 'eventType', event_type, 'userId', changed_id)
    );
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER users_sync_outbox
AFTER INSERT OR UPDATE OR DELETE ON users
FOR EACH ROW EXECUTE FUNCTION enqueue_user_sync();

-- Existing profiles must be published as well as future changes.
WITH numbered AS (
    SELECT nextval('user_sync_outbox_id_seq') AS event_id, id FROM users ORDER BY id
)
INSERT INTO user_sync_outbox (id, payload)
SELECT event_id, jsonb_build_object(
    'eventId', event_id,
    'eventType', 'USER_CREATED',
    'userId', id
)
FROM numbered;
