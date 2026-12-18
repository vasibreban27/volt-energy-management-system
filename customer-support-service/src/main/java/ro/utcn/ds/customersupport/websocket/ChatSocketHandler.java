package ro.utcn.ds.customersupport.websocket;

import ro.utcn.ds.customersupport.repository.ChatStore;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class ChatSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(ChatSocketHandler.class);
    private record Connected(WebSocketSession socket, Instant expiresAt, boolean admin) {}
    private final ChatStore store;
    private final JsonMapper mapper;
    private final ConcurrentHashMap<UUID, ConcurrentHashMap<String, Connected>> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if (!(session.getPrincipal() instanceof JwtAuthenticationToken auth)) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        UUID userId = UUID.fromString(auth.getName());
        boolean admin = "ADMIN".equals(auth.getToken().getClaimAsString("role"));
        sessions.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>()).put(session.getId(),
                new Connected(new ConcurrentWebSocketSessionDecorator(session, 5_000, 256 * 1024),
                        auth.getToken().getExpiresAt(), admin));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage input) throws Exception {
        if (!(session.getPrincipal() instanceof JwtAuthenticationToken auth)) return;
        UUID sender = UUID.fromString(auth.getName());
        boolean admin = "ADMIN".equals(auth.getToken().getClaimAsString("role"));
        if (auth.getToken().getExpiresAt() == null || !auth.getToken().getExpiresAt().isAfter(Instant.now())) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        String requestedMessageId = null;
        try {
            var data = mapper.readTree(input.getPayload());
            requestedMessageId = data.path("clientMessageId").asText(null);
            if (!"chat.send".equals(data.path("type").asText())) throw new IllegalArgumentException("Unsupported event");
            String body = data.path("body").asText("");
            UUID clientMessageId = UUID.fromString(data.path("clientMessageId").asText());
            UUID conversationId = data.hasNonNull("conversationId")
                    ? UUID.fromString(data.get("conversationId").asText()) : null;
            ChatStore.Message saved = store.save(conversationId, sender, displayName(auth), admin, clientMessageId, body);
            String event = mapper.writeValueAsString(Map.of("type", "chat.message", "message", saved));
            UUID clientId = store.clientId(saved.conversationId());
            sendTo(clientId, event);
            for (var entry : sessions.entrySet()) {
                if (!entry.getKey().equals(clientId) && entry.getValue().values().stream().anyMatch(Connected::admin))
                    sendTo(entry.getKey(), event);
            }
        } catch (Exception exception) {
            log.debug("Rejected chat message from {}: {}", sender, exception.getMessage());
            var error = new java.util.LinkedHashMap<String, Object>();
            error.put("type", "chat.error");
            error.put("message", "Mesajul nu a putut fi trimis.");
            // Lets the browser mark only the rejected message as failed.
            if (requestedMessageId != null) error.put("clientMessageId", requestedMessageId);
            // Send through the thread-safe decorator; a broadcast may be writing to this session concurrently.
            var connections = sessions.get(sender);
            Connected connected = connections == null ? null : connections.get(session.getId());
            (connected == null ? session : connected.socket()).sendMessage(new TextMessage(mapper.writeValueAsString(error)));
        }
    }

    private static String displayName(JwtAuthenticationToken auth) {
        for (String claim : new String[]{"name", "username", "email"}) {
            String value = auth.getToken().getClaimAsString(claim);
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private void sendTo(UUID userId, String event) {
        var connections = sessions.get(userId);
        if (connections == null) return;
        for (var entry : connections.entrySet()) {
            Connected connected = entry.getValue();
            try {
                if (!connected.socket().isOpen() || connected.expiresAt() == null ||
                        !connected.expiresAt().isAfter(Instant.now())) {
                    connected.socket().close(CloseStatus.POLICY_VIOLATION);
                    connections.remove(entry.getKey());
                } else connected.socket().sendMessage(new TextMessage(event));
            } catch (Exception exception) {
                connections.remove(entry.getKey());
                log.warn("Could not deliver chat event to userId={}: {}", userId, exception.getMessage());
            }
        }
        if (connections.isEmpty()) sessions.remove(userId, connections);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { remove(session); }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        remove(session);
        session.close(CloseStatus.SERVER_ERROR);
    }

    private void remove(WebSocketSession session) {
        if (session.getPrincipal() == null) return;
        try {
            UUID userId = UUID.fromString(session.getPrincipal().getName());
            var connections = sessions.get(userId);
            if (connections != null) {
                connections.remove(session.getId());
                if (connections.isEmpty()) sessions.remove(userId, connections);
            }
        } catch (IllegalArgumentException ignored) { }
    }
}
