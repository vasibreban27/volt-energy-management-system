package ro.utcn.ds.customersupport.repository;

import ro.utcn.ds.customersupport.domain.SupportMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class SupportRepository {
    private final JdbcTemplate jdbc;

    public SupportMessage create(UUID userId, String question, String ruleAnswer) {
        UUID id = UUID.randomUUID();
        if (ruleAnswer == null) {
            jdbc.update("INSERT INTO support_messages (id, user_id, question, status) VALUES (?, ?, ?, 'PENDING')",
                    id, userId, question);
        } else {
            jdbc.update("""
                    INSERT INTO support_messages (id, user_id, question, answer, source, status, answered_at)
                    VALUES (?, ?, ?, ?, 'RULE', 'ANSWERED', CURRENT_TIMESTAMP)
                    """, id, userId, question, ruleAnswer);
        }
        return jdbc.queryForObject("""
                SELECT id, user_id, question, answer, source, status, created_at, answered_at
                FROM support_messages WHERE id = ?
                """, (rs, row) -> map(rs), id);
    }

    /** Questions of this user that still wait for an AI answer. */
    public int countOpen(UUID userId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM support_messages WHERE user_id = ? AND status IN ('PENDING', 'PROCESSING')
                """, Integer.class, userId);
    }

    /** Questions of this user sent to the AI provider (not answered by a local rule) since {@code since}. */
    public int countAiQuestionsSince(UUID userId, java.time.Instant since) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM support_messages
                WHERE user_id = ? AND (source IS NULL OR source <> 'RULE') AND created_at >= ?
                """, Integer.class, userId, Timestamp.from(since));
    }

    public List<SupportMessage> recent(UUID userId) {
        var result = jdbc.query("""
                SELECT id, user_id, question, answer, source, status, created_at, answered_at
                FROM support_messages WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT 50
                """, (rs, row) -> map(rs), userId);
        return result.reversed();
    }

    private SupportMessage map(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp answered = rs.getTimestamp("answered_at");
        return new SupportMessage(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getString("question"), rs.getString("answer"), rs.getString("source"),
                // A claimed question is still "pending" from the client's point of view.
                "PROCESSING".equals(rs.getString("status")) ? "PENDING" : rs.getString("status"),
                rs.getTimestamp("created_at").toInstant(),
                answered == null ? null : answered.toInstant());
    }
}
