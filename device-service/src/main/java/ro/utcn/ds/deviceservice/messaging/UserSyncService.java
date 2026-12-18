package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.exception.ErrorMessages;
import ro.utcn.ds.deviceservice.service.DeviceOwnershipService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserSyncService {
    private final JdbcTemplate jdbc;
    private final DeviceOwnershipService ownership;

    @Transactional
    public void apply(long eventId, String eventType, UUID userId) {
        boolean active = switch (eventType) {
            case "USER_CREATED", "USER_UPDATED" -> true;
            case "USER_DELETED" -> false;
            default -> throw new IllegalArgumentException("Unknown user event type: " + eventType);
        };
        int changed = jdbc.update("""
                INSERT INTO known_users (user_id, active, last_event_id) VALUES (?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET
                    active = EXCLUDED.active, last_event_id = EXCLUDED.last_event_id
                WHERE known_users.last_event_id < EXCLUDED.last_event_id
                """, userId, active, eventId);
        if (changed != 0 && !active) {
            ownership.releaseDeletedUser(userId);
        }
    }

    public boolean isKnownActive(UUID userId) {
        Boolean active = jdbc.query("SELECT active FROM known_users WHERE user_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null, userId);
        if (Boolean.FALSE.equals(active)) {
            throw new BusinessException(ErrorMessages.USER_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
        return Boolean.TRUE.equals(active);
    }
}
