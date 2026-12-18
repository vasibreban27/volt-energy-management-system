package ro.utcn.ds.deviceservice.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@Profile("messaging")
@EnableScheduling
@RequiredArgsConstructor
public class DeviceSyncOutboxPublisher {
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;

    private record PendingEvent(long id, String payload) {}

    @Scheduled(fixedDelayString = "${app.sync.outbox-poll-delay:5s}")
    @Transactional
    public void publishPending() {
        List<PendingEvent> batch = jdbc.query("""
                SELECT id, payload::text FROM device_sync_outbox
                WHERE published_at IS NULL ORDER BY id LIMIT 100
                FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new PendingEvent(rs.getLong(1), rs.getString(2)));
        rabbit.setMandatory(true);
        for (PendingEvent event : batch) {
            try {
                CorrelationData correlation = new CorrelationData(Long.toString(event.id()));
                rabbit.convertAndSend("sync.events", "device.changed", event.payload(), correlation);
                CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirm.isAck() || correlation.getReturned() != null) {
                    throw new IllegalStateException("Device sync event was not routed: " + event.id());
                }
                jdbc.update("UPDATE device_sync_outbox SET published_at = CURRENT_TIMESTAMP WHERE id = ?", event.id());
            } catch (Exception exception) {
                throw new IllegalStateException("Could not publish device sync event " + event.id(), exception);
            }
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void removeOldPublishedEvents() {
        jdbc.update("""
                DELETE FROM device_sync_outbox
                WHERE published_at < CURRENT_TIMESTAMP - INTERVAL '7 days'
                """);
    }
}
