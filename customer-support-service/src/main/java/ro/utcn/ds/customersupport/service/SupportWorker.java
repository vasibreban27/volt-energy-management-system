package ro.utcn.ds.customersupport.service;

import ro.utcn.ds.customersupport.client.GeminiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Answers queued questions with the AI provider.
 *
 * <ul>
 *   <li>Questions are claimed (status PROCESSING) in one short statement, and the provider is called
 *       with no transaction or row lock open.</li>
 *   <li>Each batch takes the oldest open question of each user first, so one user cannot push
 *       everyone else to the back of the queue.</li>
 *   <li>Temporary provider failures (HTTP 429/5xx, timeouts) are retried with backoff; only the
 *       last attempt stores the "unavailable" answer.</li>
 * </ul>
 */
@Component
public class SupportWorker {
    private static final Logger log = LoggerFactory.getLogger(SupportWorker.class);
    static final String UNAVAILABLE =
            "Asistentul AI nu este disponibil momentan. Te rugăm să încerci din nou sau să contactezi administratorul.";
    static final int MAX_ATTEMPTS = 3;
    private static final int BATCH_SIZE = 5;
    private static final Duration FIRST_RETRY_DELAY = Duration.ofSeconds(30);
    /** A claim older than this belongs to a worker that stopped mid-call; the question is queued again. */
    private static final Duration STALE_CLAIM = Duration.ofMinutes(5);

    private record Claimed(UUID id, String question, int attempts) {}
    private final JdbcTemplate jdbc;
    private final GeminiClient gemini;

    public SupportWorker(JdbcTemplate jdbc, GeminiClient gemini) {
        this.jdbc = jdbc;
        this.gemini = gemini;
    }

    @Scheduled(fixedDelayString = "${app.support.process-interval:1s}")
    public void processPending() {
        jdbc.update("""
                UPDATE support_messages SET status = 'PENDING', claimed_at = NULL
                WHERE status = 'PROCESSING' AND claimed_at < CURRENT_TIMESTAMP - make_interval(secs => ?)
                """, STALE_CLAIM.toSeconds());
        var claimed = jdbc.query("""
                WITH oldest_per_user AS (
                    SELECT DISTINCT ON (user_id) id, created_at FROM support_messages
                    WHERE status = 'PENDING' AND (next_attempt_at IS NULL OR next_attempt_at <= CURRENT_TIMESTAMP)
                    ORDER BY user_id, created_at, id
                ), batch AS (
                    SELECT id FROM oldest_per_user ORDER BY created_at, id LIMIT ?
                )
                UPDATE support_messages message
                SET status = 'PROCESSING', claimed_at = CURRENT_TIMESTAMP, attempts = message.attempts + 1
                FROM batch WHERE message.id = batch.id AND message.status = 'PENDING'
                RETURNING message.id, message.question, message.attempts
                """, (rs, row) -> new Claimed(rs.getObject("id", UUID.class), rs.getString("question"),
                rs.getInt("attempts")), BATCH_SIZE);
        for (Claimed request : claimed) {
            if (Thread.currentThread().isInterrupted()) {
                requeue(request.id(), Duration.ZERO);
                continue;
            }
            answer(request);
        }
    }

    private void answer(Claimed request) {
        try {
            complete(request.id(), gemini.answer(request.question()), "AI");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            requeue(request.id(), Duration.ZERO);
        } catch (GeminiClient.TemporaryFailure temporary) {
            if (request.attempts() < MAX_ATTEMPTS) {
                Duration delay = FIRST_RETRY_DELAY.multipliedBy(1L << (request.attempts() - 1));
                log.warn("AI provider temporarily unavailable for support message id={} attempt={}: {}; retrying in {}s",
                        request.id(), request.attempts(), temporary.getMessage(), delay.toSeconds());
                requeue(request.id(), delay);
            } else {
                log.warn("AI provider still unavailable for support message id={} after {} attempts: {}",
                        request.id(), request.attempts(), temporary.getMessage());
                complete(request.id(), UNAVAILABLE, "UNAVAILABLE");
            }
        } catch (Exception failure) {
            log.warn("AI response unavailable for support message id={}: {}", request.id(), failure.getMessage());
            complete(request.id(), UNAVAILABLE, "UNAVAILABLE");
        }
    }

    private void complete(UUID id, String answer, String source) {
        jdbc.update("""
                UPDATE support_messages SET answer = ?, source = ?, status = 'ANSWERED',
                answered_at = CURRENT_TIMESTAMP, claimed_at = NULL, next_attempt_at = NULL
                WHERE id = ? AND status = 'PROCESSING'
                """, answer, source, id);
    }

    private void requeue(UUID id, Duration delay) {
        jdbc.update("""
                UPDATE support_messages SET status = 'PENDING', claimed_at = NULL,
                next_attempt_at = CURRENT_TIMESTAMP + make_interval(secs => ?)
                WHERE id = ? AND status = 'PROCESSING'
                """, delay.toSeconds(), id);
    }
}
