package ro.utcn.ds.websocketservice;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import ro.utcn.ds.websocketservice.messaging.AlertConsumer;
import ro.utcn.ds.websocketservice.websocket.AlertWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AlertWebSocketHandlerTest {
    @Test
    void deliversOnlyToTheAuthenticatedOwner() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        AlertWebSocketHandler handler = new AlertWebSocketHandler();
        WebSocketSession ownerSession = session(owner, "owner");
        WebSocketSession otherSession = session(other, "other");
        handler.afterConnectionEstablished(ownerSession);
        handler.afterConnectionEstablished(otherSession);

        String event = "{\"type\":\"OVERCONSUMPTION\",\"id\":\"" + UUID.randomUUID()
                + "\",\"userId\":\"" + owner + "\"}";
        new AlertConsumer(handler, new JsonMapper()).onAlert(event);

        verify(ownerSession).sendMessage(any(TextMessage.class));
        verify(otherSession, never()).sendMessage(any(TextMessage.class));
        handler.afterConnectionClosed(ownerSession, CloseStatus.NORMAL);
        handler.sendToUser(owner, event);
        verify(ownerSession, times(1)).sendMessage(any(TextMessage.class));
    }

    @Test
    void deliversToConnectedAdminsButNotOtherClients() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        AlertWebSocketHandler handler = new AlertWebSocketHandler();
        WebSocketSession ownerSession = session(owner, "owner", "CLIENT");
        WebSocketSession adminSession = session(admin, "admin", "ADMIN");
        WebSocketSession otherSession = session(other, "other", "CLIENT");
        handler.afterConnectionEstablished(ownerSession);
        handler.afterConnectionEstablished(adminSession);
        handler.afterConnectionEstablished(otherSession);

        String event = "{\"type\":\"OVERCONSUMPTION\",\"id\":\"" + UUID.randomUUID()
                + "\",\"userId\":\"" + owner + "\"}";
        new AlertConsumer(handler, new JsonMapper()).onAlert(event);

        verify(ownerSession).sendMessage(any(TextMessage.class));
        verify(adminSession).sendMessage(any(TextMessage.class));
        verify(otherSession, never()).sendMessage(any(TextMessage.class));
    }

    @Test
    void rejectsSocketWithoutJwtAndInvalidAlertType() throws Exception {
        AlertWebSocketHandler handler = new AlertWebSocketHandler();
        WebSocketSession session = mock(WebSocketSession.class);
        handler.afterConnectionEstablished(session);
        verify(session).close(CloseStatus.POLICY_VIOLATION);
        assertThrows(IllegalArgumentException.class,
                () -> new AlertConsumer(handler, new JsonMapper()).onAlert("{\"type\":\"UNKNOWN\"}"));
    }

    private WebSocketSession session(UUID userId, String id) {
        return session(userId, id, "CLIENT");
    }

    private WebSocketSession session(UUID userId, String id, String role) {
        WebSocketSession session = mock(WebSocketSession.class);
        Jwt jwt = Jwt.withTokenValue("test")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("role", role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(120))
                .build();
        when(session.getPrincipal()).thenReturn(new JwtAuthenticationToken(jwt));
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }
}
