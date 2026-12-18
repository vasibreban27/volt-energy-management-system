package ro.utcn.ds.websocketservice.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AlertWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(AlertWebSocketHandler.class);

    private record Connected(WebSocketSession session, Instant expiresAt, boolean admin) {}
    private final ConcurrentHashMap<UUID, ConcurrentHashMap<String, Connected>> sessions =
            new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if (!(session.getPrincipal() instanceof JwtAuthenticationToken authentication)) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        UUID userId = UUID.fromString(authentication.getName());
        var safeSession = new ConcurrentWebSocketSessionDecorator(session, 5_000, 256 * 1024);
        boolean admin = "ADMIN".equals(authentication.getToken().getClaimAsString("role"));
        sessions.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>())
                .put(session.getId(), new Connected(safeSession, authentication.getToken().getExpiresAt(), admin));
        log.info("Alert socket connected userId={} admin={}", userId, admin);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        remove(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        remove(session);
        session.close(CloseStatus.SERVER_ERROR);
    }

    /** Delivers an alert to the device owner and to every connected administrator. */
    public void sendToOwnerAndAdmins(UUID ownerId, String json) {
        var recipients = new java.util.LinkedHashSet<UUID>();
        recipients.add(ownerId);
        sessions.forEach((userId, connections) -> {
            if (connections.values().stream().anyMatch(Connected::admin)) recipients.add(userId);
        });
        recipients.forEach(userId -> sendToUser(userId, json));
    }

    public void sendToUser(UUID userId, String json) {
        var connections = sessions.get(userId);
        if (connections == null) {
            log.debug("No active alert socket for userId={}", userId);
            return;
        }
        for (var entry : connections.entrySet()) {
            Connected connected = entry.getValue();
            try {
                if (!connected.session().isOpen() || connected.expiresAt() == null
                        || !connected.expiresAt().isAfter(Instant.now())) {
                    connected.session().close(CloseStatus.POLICY_VIOLATION);
                    connections.remove(entry.getKey());
                    continue;
                }
                connected.session().sendMessage(new TextMessage(json));
                log.debug("Delivered alert to userId={} sessionId={}", userId, entry.getKey());
            } catch (IOException | RuntimeException exception) {
                connections.remove(entry.getKey());
                log.warn("Could not deliver alert to userId={}: {}", userId, exception.getMessage());
            }
        }
        if (connections.isEmpty()) sessions.remove(userId, connections);
    }

    public boolean hasConnection(UUID userId) {
        var connections = sessions.get(userId);
        return connections != null && !connections.isEmpty();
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
        } catch (IllegalArgumentException ignored) {
            // The connection was never registered.
        }
    }
}
