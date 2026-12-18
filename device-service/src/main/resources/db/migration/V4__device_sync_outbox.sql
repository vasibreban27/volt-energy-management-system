CREATE SEQUENCE device_sync_outbox_id_seq;

CREATE TABLE device_sync_outbox (
    id BIGINT PRIMARY KEY DEFAULT nextval('device_sync_outbox_id_seq'),
    payload JSONB NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_device_sync_outbox_pending ON device_sync_outbox (id)
    WHERE published_at IS NULL;

CREATE FUNCTION enqueue_device_sync() RETURNS trigger AS $$
DECLARE
    event_id BIGINT;
    snapshot devices%ROWTYPE;
    event_type TEXT;
BEGIN
    event_id := nextval('device_sync_outbox_id_seq');
    IF TG_OP = 'DELETE' THEN
        snapshot := OLD;
        event_type := 'DEVICE_DELETED';
    ELSE
        snapshot := NEW;
        event_type := CASE WHEN TG_OP = 'INSERT' THEN 'DEVICE_CREATED' ELSE 'DEVICE_UPDATED' END;
    END IF;

    INSERT INTO device_sync_outbox (id, payload) VALUES (
        event_id,
        jsonb_build_object(
            'eventId', event_id,
            'eventType', event_type,
            'deviceId', snapshot.id,
            'name', snapshot.name,
            'maxConsumption', snapshot.max_consumption,
            'userId', CASE WHEN TG_OP = 'DELETE' THEN NULL ELSE snapshot.user_id END
        )
    );
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER devices_sync_outbox
AFTER INSERT OR UPDATE OR DELETE ON devices
FOR EACH ROW EXECUTE FUNCTION enqueue_device_sync();

-- Snapshot devices already present when synchronization is enabled.
DO $$
DECLARE
    device_row devices%ROWTYPE;
    event_id BIGINT;
BEGIN
    FOR device_row IN SELECT * FROM devices ORDER BY id LOOP
        event_id := nextval('device_sync_outbox_id_seq');
        INSERT INTO device_sync_outbox (id, payload) VALUES (
            event_id,
            jsonb_build_object(
                'eventId', event_id,
                'eventType', 'DEVICE_CREATED',
                'deviceId', device_row.id,
                'name', device_row.name,
                'maxConsumption', device_row.max_consumption,
                'userId', device_row.user_id
            )
        );
    END LOOP;
END;
$$;
