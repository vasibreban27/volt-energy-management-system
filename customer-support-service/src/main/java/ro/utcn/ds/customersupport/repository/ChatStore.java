package ro.utcn.ds.customersupport.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatStore {
    public record Conversation(UUID id, UUID clientId, String clientName, Instant createdAt, Instant updatedAt) {}
    public record Message(UUID id, UUID conversationId, UUID senderId, String senderRole, String senderName,
                          UUID clientMessageId, String body, Instant createdAt) {}
    private final JdbcTemplate jdbc;

    public List<Conversation> conversations(UUID userId, boolean admin) {
        String sql = "SELECT id, client_id, client_name, created_at, updated_at FROM chat_conversations " +
                (admin ? "ORDER BY updated_at DESC LIMIT 100" : "WHERE client_id = ? ORDER BY updated_at DESC LIMIT 1");
        return admin ? jdbc.query(sql, this::conversation) : jdbc.query(sql, this::conversation, userId);
    }

    public Conversation accessible(UUID conversationId, UUID userId, boolean admin) {
        var matches = jdbc.query("SELECT id, client_id, client_name, created_at, updated_at FROM chat_conversations WHERE id = ? " +
                        (admin ? "" : "AND client_id = ?"), this::conversation,
                admin ? new Object[]{conversationId} : new Object[]{conversationId, userId});
        if (matches.isEmpty()) throw new IllegalArgumentException("Conversation is not accessible");
        return matches.getFirst();
    }

    public List<Message> messages(UUID conversationId, UUID userId, boolean admin) {
        accessible(conversationId, userId, admin);
        return jdbc.query("""
                SELECT id, conversation_id, sender_id, sender_role, sender_name, client_message_id, body, created_at
                FROM chat_messages WHERE conversation_id = ? ORDER BY created_at DESC, id DESC LIMIT 100
                """, this::message, conversationId).reversed();
    }

    @Transactional
    public Message save(UUID conversationId, UUID senderId, boolean admin, UUID clientMessageId, String body) {
        return save(conversationId, senderId, null, admin, clientMessageId, body);
    }

    @Transactional
    public Message save(UUID conversationId, UUID senderId, String senderName, boolean admin,
                        UUID clientMessageId, String body) {
        if (body == null || body.isBlank() || body.length() > 2000) throw new IllegalArgumentException("Message length must be 1–2000");
        if (clientMessageId == null) throw new IllegalArgumentException("clientMessageId is required");
        UUID target;
        if (admin) {
            if (conversationId == null) throw new IllegalArgumentException("conversationId is required for admin");
            accessible(conversationId, senderId, true);
            target = conversationId;
        } else {
            jdbc.update("""
                    INSERT INTO chat_conversations (id, client_id, client_name) VALUES (?, ?, ?)
                    ON CONFLICT (client_id) DO UPDATE
                    SET client_name = COALESCE(EXCLUDED.client_name, chat_conversations.client_name)
                    """, UUID.randomUUID(), senderId, displayName(senderName));
            target = jdbc.queryForObject("SELECT id FROM chat_conversations WHERE client_id = ?", UUID.class, senderId);
            if (conversationId != null && !conversationId.equals(target))
                throw new IllegalArgumentException("Conversation is not accessible");
        }
        var existing = jdbc.query("""
                SELECT id, conversation_id, sender_id, sender_role, sender_name, client_message_id, body, created_at
                FROM chat_messages WHERE sender_id = ? AND client_message_id = ?
                """, this::message, senderId, clientMessageId);
        if (!existing.isEmpty()) {
            if (!existing.getFirst().conversationId().equals(target)) throw new IllegalArgumentException("Message ID belongs to another conversation");
            return existing.getFirst();
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO chat_messages (id, conversation_id, sender_id, sender_role, sender_name, client_message_id, body)
                VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (sender_id, client_message_id) DO NOTHING
                """, id, target, senderId, admin ? "ADMIN" : "CLIENT", displayName(senderName), clientMessageId, body.trim());
        jdbc.update("UPDATE chat_conversations SET updated_at = CURRENT_TIMESTAMP WHERE id = ?", target);
        return jdbc.queryForObject("""
                SELECT id, conversation_id, sender_id, sender_role, sender_name, client_message_id, body, created_at
                FROM chat_messages WHERE sender_id = ? AND client_message_id = ?
                """, this::message, senderId, clientMessageId);
    }

    private static String displayName(String name) {
        if (name == null || name.isBlank()) return null;
        String trimmed = name.strip();
        return trimmed.length() > 200 ? trimmed.substring(0, 200) : trimmed;
    }

    public UUID clientId(UUID conversationId) {
        return jdbc.queryForObject("SELECT client_id FROM chat_conversations WHERE id = ?", UUID.class, conversationId);
    }

    private Conversation conversation(ResultSet rs, int row) throws SQLException {
        return new Conversation(rs.getObject("id", UUID.class), rs.getObject("client_id", UUID.class),
                rs.getString("client_name"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    }
    private Message message(ResultSet rs, int row) throws SQLException {
        return new Message(rs.getObject("id", UUID.class), rs.getObject("conversation_id", UUID.class),
                rs.getObject("sender_id", UUID.class), rs.getString("sender_role"), rs.getString("sender_name"),
                rs.getObject("client_message_id", UUID.class), rs.getString("body"),
                rs.getTimestamp("created_at").toInstant());
    }
}
