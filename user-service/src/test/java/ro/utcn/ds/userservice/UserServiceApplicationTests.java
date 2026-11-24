package ro.utcn.ds.userservice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import ro.utcn.ds.userservice.support.PostgresTestConfiguration;
import ro.utcn.ds.userservice.messaging.UserSnapshotService;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class UserServiceApplicationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired UserSnapshotService snapshots;

    @Test
    void contextLoads() {
    }

    @Test
    void userChangesAndSnapshotCreateSyncEvents() {
        UUID id = UUID.randomUUID();
        String username = "sync-" + id.toString().substring(0, 8);
        jdbc.update("""
                INSERT INTO users (id, username, first_name, last_name, email, role)
                VALUES (?, ?, 'Test', 'User', ?, 'CLIENT')
                """, id, username, username + "@example.com");
        jdbc.update("UPDATE users SET first_name = 'Updated' WHERE id = ?", id);

        Integer currentUsers = jdbc.queryForObject("SELECT count(*) FROM users", Integer.class);
        assertEquals(currentUsers, snapshots.enqueueCurrentUsers());
        jdbc.update("DELETE FROM users WHERE id = ?", id);

        assertEquals(1, countEvents(id, "USER_CREATED"));
        assertEquals(2, countEvents(id, "USER_UPDATED"));
        assertEquals(1, countEvents(id, "USER_DELETED"));
    }

    private Integer countEvents(UUID id, String type) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM user_sync_outbox
                WHERE payload->>'userId' = ? AND payload->>'eventType' = ?
                AND (payload->>'eventId')::bigint = id
                """, Integer.class, id.toString(), type);
    }

}
