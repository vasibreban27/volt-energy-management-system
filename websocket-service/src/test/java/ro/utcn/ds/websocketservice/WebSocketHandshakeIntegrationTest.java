package ro.utcn.ds.websocketservice;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import ro.utcn.ds.websocketservice.websocket.AlertWebSocketHandler;
import ro.utcn.ds.websocketservice.websocket.SupportWebSocketHandler;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.rabbitmq.dynamic=false",
        "logging.level.ro.utcn.ds.websocketservice.websocket=DEBUG",
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=auth-service"
})
class WebSocketHandshakeIntegrationTest {
    @Value("${local.server.port}") int port;
    @Autowired AlertWebSocketHandler handler;
    @Autowired SupportWebSocketHandler supportHandler;

    @Test
    void requiresJwtCookieAndDeliversToAuthenticatedSocket() throws Exception {
        URI uri = URI.create("ws://localhost:" + port + "/ws/alerts");
        var unauthorized = assertThrows(CompletionException.class,
                () -> HttpClient.newHttpClient().newWebSocketBuilder()
                        .header("Origin", "http://localhost:8000")
                        .buildAsync(uri, new WebSocket.Listener() {}).join());
        assertInstanceOf(WebSocketHandshakeException.class, unauthorized.getCause());
        assertEquals(401, ((WebSocketHandshakeException) unauthorized.getCause()).getResponse().statusCode());

        UUID userId = UUID.randomUUID();
        CompletableFuture<String> received = new CompletableFuture<>();
        WebSocket socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Origin", "http://localhost:8000")
                .header("Cookie", "access_token=" + token(userId))
                .buildAsync(uri, new WebSocket.Listener() {
                    @Override public void onOpen(WebSocket webSocket) { webSocket.request(1); }
                    @Override public CompletableFuture<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                        received.complete(data.toString());
                        webSocket.request(1);
                        return null;
                    }
                    @Override public void onError(WebSocket webSocket, Throwable error) {
                        received.completeExceptionally(error);
                    }
                }).get(5, TimeUnit.SECONDS);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!handler.hasConnection(userId) && System.nanoTime() < deadline) {
                Thread.sleep(10);
            }
            assertTrue(handler.hasConnection(userId));
            String event = "{\"type\":\"OVERCONSUMPTION\",\"id\":\"" + UUID.randomUUID() + "\"}";
            handler.sendToUser(userId, event);
            assertEquals(event, received.get(5, TimeUnit.SECONDS));
        } finally {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void supportSocketDeliversOnlyAfterAuthenticatedHandshake() throws Exception {
        UUID userId = UUID.randomUUID();
        CompletableFuture<String> received = new CompletableFuture<>();
        WebSocket socket = HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Origin", "http://localhost:8000")
                .header("Cookie", "access_token=" + token(userId))
                .buildAsync(URI.create("ws://localhost:" + port + "/ws/support"), new WebSocket.Listener() {
                    @Override public void onOpen(WebSocket webSocket) { webSocket.request(1); }
                    @Override public CompletableFuture<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                        received.complete(data.toString());
                        webSocket.request(1);
                        return null;
                    }
                }).get(5, TimeUnit.SECONDS);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!supportHandler.hasConnection(userId) && System.nanoTime() < deadline) Thread.sleep(10);
            assertTrue(supportHandler.hasConnection(userId));
            String event = "{\"type\":\"SUPPORT_REPLY\",\"id\":\"" + UUID.randomUUID() + "\"}";
            supportHandler.sendToUser(userId, event);
            assertEquals(event, received.get(5, TimeUnit.SECONDS));
        } finally {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        }
    }

    private String token(UUID userId) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer("auth-service").subject(userId.toString()).claim("role", "CLIENT")
                .claim("token_type", "access").issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(120))).build());
        jwt.sign(new MACSigner(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")));
        return jwt.serialize();
    }
}
