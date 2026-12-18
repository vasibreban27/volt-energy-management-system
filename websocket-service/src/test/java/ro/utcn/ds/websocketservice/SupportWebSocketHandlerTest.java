package ro.utcn.ds.websocketservice;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import ro.utcn.ds.websocketservice.messaging.SupportConsumer;
import ro.utcn.ds.websocketservice.websocket.SupportWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SupportWebSocketHandlerTest {
    @Test
    void sendsOnlyToTheQuestionOwnerAndRejectsOtherEventTypes() throws Exception {
        UUID owner = UUID.randomUUID();
        SupportWebSocketHandler handler = new SupportWebSocketHandler();
        WebSocketSession ownerSocket = session(owner, "owner");
        WebSocketSession otherSocket = session(UUID.randomUUID(), "other");
        handler.afterConnectionEstablished(ownerSocket);
        handler.afterConnectionEstablished(otherSocket);
        new SupportConsumer(handler, new JsonMapper()).onReply("{\"type\":\"SUPPORT_REPLY\",\"userId\":\"" + owner + "\"}");
        verify(ownerSocket).sendMessage(any(TextMessage.class));
        verify(otherSocket, never()).sendMessage(any(TextMessage.class));
        assertThrows(IllegalArgumentException.class,
                () -> new SupportConsumer(handler, new JsonMapper()).onReply("{\"type\":\"OTHER\"}"));
    }

    private WebSocketSession session(UUID userId, String id) {
        WebSocketSession socket = mock(WebSocketSession.class);
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "HS256")
                .subject(userId.toString()).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(120)).build();
        when(socket.getPrincipal()).thenReturn(new JwtAuthenticationToken(jwt));
        when(socket.getId()).thenReturn(id);
        when(socket.isOpen()).thenReturn(true);
        return socket;
    }
}
