package ro.utcn.ds.customersupport.service;

import ro.utcn.ds.customersupport.client.GeminiClient;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class SupportWorker {
    private static final Logger log = LoggerFactory.getLogger(SupportWorker.class);
    private static final String UNAVAILABLE =
            "Asistentul AI nu este disponibil momentan. Te rugăm să încerci din nou sau să contactezi administratorul.";

    private record Pending(UUID id, String question) {}
    private final JdbcTemplate jdbc;
    private final GeminiClient gemini;

    @Scheduled(fixedDelayString = "${app.support.process-interval:1s}")
    @Transactional
    public void processPending() {
        var pending = jdbc.query("""
                SELECT id, question FROM support_messages WHERE status = 'PENDING'
                ORDER BY created_at, id LIMIT 5 FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new Pending(rs.getObject("id", UUID.class), rs.getString("question")));
        for (Pending request : pending) {
            String answer;
            String source;
            try {
                answer = gemini.answer(request.question());
                source = "AI";
            } catch (Exception exception) {
                answer = UNAVAILABLE;
                source = "UNAVAILABLE";
                log.warn("AI response unavailable for support message id={}: {}", request.id(), exception.getMessage());
            }
            jdbc.update("""
                    UPDATE support_messages SET answer = ?, source = ?, status = 'ANSWERED',
                    answered_at = CURRENT_TIMESTAMP WHERE id = ?
                    """, answer, source, request.id());
        }
    }
}
