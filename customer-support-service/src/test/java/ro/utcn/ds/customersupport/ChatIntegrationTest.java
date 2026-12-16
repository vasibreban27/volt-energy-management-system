package ro.utcn.ds.customersupport;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${SUPPORT_TEST_DB_URL}",
        "spring.datasource.username=${SUPPORT_TEST_DB_USER}",
        "spring.datasource.password=${SUPPORT_TEST_DB_PASSWORD:}",
        "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jwt.issuer=auth-service",
        "app.support.process-interval=1h",
        "spring.rabbitmq.dynamic=false"
})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "SUPPORT_TEST_DB_URL", matches = ".+")
class ChatIntegrationTest {
    @Value("${local.server.port}") int port;
    private final JsonMapper mapper = new JsonMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    private record Connected(WebSocket socket, LinkedBlockingQueue<String> events) {
        String next() throws Exception {
            String event = events.poll(5, TimeUnit.SECONDS);
            assertNotNull(event, "WebSocket event was not delivered");
            return event;
        }
    }

    @Test
    void clientAndAdminExchangeMessagesWithoutPollingAndHistoryIsScoped() throws Exception {
        var unauthorized = assertThrows(CompletionException.class,
                () -> http.newWebSocketBuilder().header("Origin", "http://localhost:8000")
                        .buildAsync(URI.create("ws://localhost:" + port + "/ws/chat"), new WebSocket.Listener() {}).join());
        assertInstanceOf(WebSocketHandshakeException.class, unauthorized.getCause());
        assertEquals(401, ((WebSocketHandshakeException) unauthorized.getCause()).getResponse().statusCode());
        UUID clientId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        Connected client = connect(clientId, "CLIENT");
        Connected admin = connect(adminId, "ADMIN");
        try {
            UUID clientMessageId = UUID.randomUUID();
            String first = mapper.writeValueAsString(java.util.Map.of("type", "chat.send",
                    "clientMessageId", clientMessageId.toString(), "body", "Bună, am nevoie de ajutor"));
            client.socket().sendText(first, true).get(5, TimeUnit.SECONDS);
            var clientEvent = mapper.readTree(client.next());
            var adminEvent = mapper.readTree(admin.next());
            assertEquals("chat.message", clientEvent.path("type").asText());
            assertEquals("Name CLIENT", clientEvent.path("message").path("senderName").asText());
            assertEquals(clientEvent.path("message").path("id").asText(), adminEvent.path("message").path("id").asText());
            UUID conversationId = UUID.fromString(clientEvent.path("message").path("conversationId").asText());
            var adminConversations = mapper.readTree(get("/api/support/conversations", adminId, "ADMIN").body());
            assertTrue(adminConversations.isArray());
            assertTrue(java.util.stream.StreamSupport.stream(adminConversations.spliterator(), false)
                    .anyMatch(item -> conversationId.toString().equals(item.path("id").asText())));
            var clientConversations = mapper.readTree(get("/api/support/conversations", clientId, "CLIENT").body());
            assertEquals(1, clientConversations.size());
            assertEquals("Name CLIENT", clientConversations.get(0).path("clientName").asText());

            String reply = mapper.writeValueAsString(java.util.Map.of("type", "chat.send",
                    "conversationId", conversationId.toString(), "clientMessageId", UUID.randomUUID().toString(),
                    "body", "Te ajut acum"));
            admin.socket().sendText(reply, true).get(5, TimeUnit.SECONDS);
            var adminReply = mapper.readTree(client.next()).path("message");
            assertEquals("ADMIN", adminReply.path("senderRole").asText());
            assertEquals("Name ADMIN", adminReply.path("senderName").asText());
            assertEquals("Te ajut acum", mapper.readTree(admin.next()).path("message").path("body").asText());

            client.socket().sendText(first, true).get(5, TimeUnit.SECONDS);
            assertEquals(clientEvent.path("message").path("id").asText(),
                    mapper.readTree(client.next()).path("message").path("id").asText());
            admin.next();
            String path = "/api/support/conversations/" + conversationId + "/messages";
            var own = get(path, clientId, "CLIENT");
            assertEquals(200, own.statusCode());
            assertEquals(2, mapper.readTree(own.body()).size());
            assertEquals(200, get(path, adminId, "ADMIN").statusCode());
            assertEquals(404, get(path, UUID.randomUUID(), "CLIENT").statusCode());
            Connected stranger = connect(UUID.randomUUID(), "CLIENT");
            try {
                stranger.socket().sendText(mapper.writeValueAsString(java.util.Map.of("type", "chat.send",
                        "conversationId", conversationId.toString(), "clientMessageId", UUID.randomUUID().toString(),
                        "body", "Intrusion")), true).get(5, TimeUnit.SECONDS);
                assertEquals("chat.error", mapper.readTree(stranger.next()).path("type").asText());
                assertEquals(2, mapper.readTree(get(path, adminId, "ADMIN").body()).size());
            } finally {
                stranger.socket().sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
            }
        } finally {
            client.socket().sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
            admin.socket().sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
        }
    }

    private Connected connect(UUID id, String role) throws Exception {
        var events = new LinkedBlockingQueue<String>();
        WebSocket socket = http.newWebSocketBuilder().header("Origin", "http://localhost:8000")
                .header("Cookie", "access_token=" + token(id, role))
                .buildAsync(URI.create("ws://localhost:" + port + "/ws/chat"), new WebSocket.Listener() {
                    @Override public void onOpen(WebSocket webSocket) { webSocket.request(1); }
                    @Override public java.util.concurrent.CompletableFuture<?> onText(WebSocket webSocket,
                            CharSequence data, boolean last) {
                        events.add(data.toString());
                        webSocket.request(1);
                        return null;
                    }
                }).get(5, TimeUnit.SECONDS);
        return new Connected(socket, events);
    }

    private HttpResponse<String> get(String path, UUID id, String role) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + token(id, role)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String token(UUID id, String role) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer("auth-service").subject(id.toString()).claim("role", role)
                .claim("name", "Name " + role).claim("token_type", "access").issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(Instant.now().plusSeconds(120))).build());
        jwt.sign(new MACSigner(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")));
        return jwt.serialize();
    }
}
