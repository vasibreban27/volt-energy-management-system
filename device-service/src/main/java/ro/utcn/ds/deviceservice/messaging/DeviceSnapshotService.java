package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeviceSnapshotService {
    private final JdbcTemplate jdbc;

    @Transactional
    public int enqueueCurrentDevices() {
        // Lock device rows before assigning event IDs, so a concurrent edit
        // cannot produce an older snapshot with a newer event ID.
        return jdbc.update("""
                WITH locked AS MATERIALIZED (
                    SELECT id, name, max_consumption, user_id
                    FROM devices ORDER BY id FOR SHARE
                ), numbered AS MATERIALIZED (
                    SELECT nextval('device_sync_outbox_id_seq') AS event_id,
                           id, name, max_consumption, user_id
                    FROM locked
                )
                INSERT INTO device_sync_outbox (id, payload)
                SELECT event_id, jsonb_build_object(
                    'eventId', event_id,
                    'eventType', 'DEVICE_UPDATED',
                    'deviceId', id,
                    'name', name,
                    'maxConsumption', max_consumption,
                    'userId', user_id
                )
                FROM numbered
                """);
    }
}
