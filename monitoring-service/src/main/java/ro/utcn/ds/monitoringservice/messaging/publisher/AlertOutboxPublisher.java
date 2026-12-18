package ro.utcn.ds.monitoringservice.messaging.publisher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@Profile("messaging")
public class AlertOutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(AlertOutboxPublisher.class);

    private record AlertRow(UUID id, UUID deviceId, UUID userId, Instant hourStart,
                            BigDecimal energyKwh, BigDecimal thresholdKwh, Instant createdAt) {}

    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;

    public AlertOutboxPublisher(JdbcTemplate jdbc,
                                @Qualifier("alertRabbitTemplate") RabbitTemplate rabbit,
                                JsonMapper mapper) {
        this.jdbc = jdbc;
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    /**
     * Publishes pending alerts and stops at the first failure. Alerts confirmed before the failure stay
     * marked when the transaction commits, so they are not delivered twice. Several monitoring replicas
     * run this concurrently; SKIP LOCKED gives each row to one of them.
     */
    @Scheduled(fixedDelayString = "${app.alerts.publish-interval:1s}")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publishPending() {
        var alerts = jdbc.query("""
                SELECT id, device_id, user_id, hour_start, energy_kwh, threshold_kwh, created_at
                FROM overconsumption_alerts
                WHERE published_at IS NULL
                ORDER BY created_at, id
                LIMIT 25 FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new AlertRow(
                rs.getObject("id", UUID.class), rs.getObject("device_id", UUID.class),
                rs.getObject("user_id", UUID.class), rs.getTimestamp("hour_start").toInstant(),
                rs.getBigDecimal("energy_kwh"), rs.getBigDecimal("threshold_kwh"),
                rs.getTimestamp("created_at").toInstant()));
        for (AlertRow alert : alerts) {
            var event = new LinkedHashMap<String, Object>();
            event.put("type", "OVERCONSUMPTION");
            event.put("id", alert.id().toString());
            event.put("deviceId", alert.deviceId().toString());
            event.put("userId", alert.userId().toString());
            event.put("hourStart", alert.hourStart().toString());
            event.put("energyKwh", alert.energyKwh());
            event.put("thresholdKwh", alert.thresholdKwh());
            event.put("createdAt", alert.createdAt().toString());
            CorrelationData confirmation = new CorrelationData(alert.id().toString());
            rabbit.convertAndSend("alerts.exchange", "overconsumption",
                    mapper.writeValueAsString(event), confirmation);
            try {
                var result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) {
                    throw new IllegalStateException("Alert was not routed to the WebSocket queue");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                log.warn("Could not publish alert id={}; retrying on the next run: {}", alert.id(), exception.getMessage());
                return;
            }
            jdbc.update("UPDATE overconsumption_alerts SET published_at = CURRENT_TIMESTAMP WHERE id = ?",
                    alert.id());
            log.info("Published overconsumption alert id={} deviceId={} userId={}",
                    alert.id(), alert.deviceId(), alert.userId());
        }
    }
}
