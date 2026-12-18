package ro.utcn.ds.deviceservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.repository.DeviceRepository;
import ro.utcn.ds.deviceservice.messaging.DeviceSnapshotService;
import ro.utcn.ds.deviceservice.messaging.UserSyncService;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import ro.utcn.ds.deviceservice.support.PostgresTestConfiguration;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class DeviceServiceApplicationTests {
    @Autowired DeviceRepository devices;
    @Autowired JdbcTemplate jdbc;
    @Autowired DeviceSnapshotService snapshots;
    @Autowired UserSyncService userSync;

    @Test
    void contextLoads() {
    }

    @Test
    void deviceMutationsCreateTransactionalSyncEvents() {
        Device device = new Device();
        device.setName("Test meter");
        device.setMaxConsumption(new BigDecimal("5.000"));
        device = devices.saveAndFlush(device);
        device.setName("Updated meter");
        devices.saveAndFlush(device);
        devices.delete(device);
        devices.flush();

        assertEquals(3, jdbc.queryForObject("""
                SELECT count(*) FROM device_sync_outbox
                WHERE payload->>'deviceId' = ?
                """, Integer.class, device.getId().toString()));
    }

    @Test
    void snapshotRequestQueuesEveryCurrentDevice() {
        Device device = new Device();
        device.setName("Snapshot meter");
        device.setMaxConsumption(new BigDecimal("3.000"));
        device = devices.saveAndFlush(device);

        Integer before = jdbc.queryForObject("SELECT count(*) FROM device_sync_outbox", Integer.class);
        int queued = snapshots.enqueueCurrentDevices();

        assertEquals(devices.count(), queued);
        assertEquals(before + queued,
                jdbc.queryForObject("SELECT count(*) FROM device_sync_outbox", Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM device_sync_outbox
                WHERE payload->>'deviceId' = ? AND payload->>'eventType' = 'DEVICE_UPDATED'
                """, Integer.class, device.getId().toString()));
    }

    @Test
    void userDeletionEventReleasesDevicesAndOldEventsCannotRestoreUser() {
        UUID owner = UUID.randomUUID();
        userSync.apply(10, "USER_CREATED", owner);
        Device device = new Device();
        device.setName("Owned meter");
        device.setMaxConsumption(new BigDecimal("2.000"));
        device.setUserId(owner);
        device = devices.saveAndFlush(device);

        userSync.apply(12, "USER_DELETED", owner);
        userSync.apply(11, "USER_UPDATED", owner);

        assertNull(devices.findById(device.getId()).orElseThrow().getUserId());
        assertThrows(BusinessException.class, () -> userSync.isKnownActive(owner));
    }

}
