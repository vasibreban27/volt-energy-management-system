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
import org.springframework.transaction.annotation.Transactional;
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

    @Scheduled(fixedDelayString = "${app.support.publish-interval:1s}")
    @Transactional
    public void publishPending() {
        var ready = jdbc.query("""
                SELECT id, user_id, question, answer, source, created_at, answered_at FROM support_messages
                WHERE status = 'ANSWERED' AND source <> 'RULE' AND published_at IS NULL
                ORDER BY answered_at, id LIMIT 25 FOR UPDATE SKIP LOCKED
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
            } catch (Exception exception) {
                throw new IllegalStateException("Could not publish support reply " + message.id(), exception);
            }
            jdbc.update("UPDATE support_messages SET published_at = CURRENT_TIMESTAMP WHERE id = ?", message.id());
            log.info("Published support reply id={} userId={}", message.id(), message.userId());
        }
    }
}
