package ro.utcn.ds.userservice.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserSnapshotService {
    private final JdbcTemplate jdbc;

    @Transactional
    public int enqueueCurrentUsers() {
        // Lock rows before assigning event IDs, preserving order against deletions.
        return jdbc.update("""
                WITH locked AS MATERIALIZED (
                    SELECT id FROM users ORDER BY id FOR SHARE
                ), numbered AS MATERIALIZED (
                    SELECT nextval('user_sync_outbox_id_seq') AS event_id, id FROM locked
                )
                INSERT INTO user_sync_outbox (id, payload)
                SELECT event_id, jsonb_build_object(
                    'eventId', event_id, 'eventType', 'USER_UPDATED', 'userId', id
                ) FROM numbered
                """);
    }
}
