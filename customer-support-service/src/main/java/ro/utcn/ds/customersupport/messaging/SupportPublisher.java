package ro.utcn.ds.customersupport.messaging;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@Profile("messaging")
@RequiredArgsConstructor
public class SupportPublisher {
    private static final Logger log = LoggerFactory.getLogger(SupportPublisher.class);
    private record Ready(UUID id, UUID userId, String question, String answer,
                         String source, Instant createdAt, Instant answeredAt) {}
    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;

    /**
     * Publishes answered AI questions one at a time and marks each as published right after its broker
     * confirmation. A failure stops the batch and leaves only the unconfirmed reply for the next run;
     * replies confirmed earlier in the batch are not sent again. Delivery is at least once, so the
     * browser deduplicates by message id. This publisher is meant to run in a single service instance.
     */
    @Scheduled(fixedDelayString = "${app.support.publish-interval:1s}")
    public void publishPending() {
        var ready = jdbc.query("""
                SELECT id, user_id, question, answer, source, created_at, answered_at FROM support_messages
                WHERE status = 'ANSWERED' AND source <> 'RULE' AND published_at IS NULL
                ORDER BY answered_at, id LIMIT 25
                """, (rs, row) -> new Ready(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("question"), rs.getString("answer"), rs.getString("source"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("answered_at").toInstant()));
        for (Ready message : ready) {
            String event = mapper.writeValueAsString(Map.of(
                    "type", "SUPPORT_REPLY", "id", message.id().toString(),
                    "userId", message.userId().toString(), "question", message.question(),
                    "answer", message.answer(), "createdAt", message.createdAt().toString(),
                    "source", message.source(), "status", "ANSWERED",
                    "answeredAt", message.answeredAt().toString()));
            CorrelationData confirmation = new CorrelationData(message.id().toString());
            rabbit.convertAndSend("support.events", "support.reply", event, confirmation);
            try {
                var result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirmation.getReturned() != null) {
                    throw new IllegalStateException("Support reply was not routed to the WebSocket queue");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                log.warn("Could not publish support reply id={}; retrying on the next run: {}",
                        message.id(), exception.getMessage());
                return;
            }
            jdbc.update("UPDATE support_messages SET published_at = CURRENT_TIMESTAMP WHERE id = ? AND published_at IS NULL",
                    message.id());
            log.info("Published support reply id={} userId={}", message.id(), message.userId());
        }
    }
}
