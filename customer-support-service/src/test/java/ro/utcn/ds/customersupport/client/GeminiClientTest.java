package ro.utcn.ds.customersupport.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.*;

class GeminiClientTest {
    @Test
    void callsGeminiWithRedactedQuestionAndParsesAnswer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> apiKey = new AtomicReference<>();
        server.createContext("/v1beta/models/gemini-test:generateContent", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            apiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            byte[] answer = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\" Verifică dispozitivul. \"}]}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            var client = new GeminiClient(new JsonMapper(), "test-key", "gemini-test",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");
            assertEquals("Verifică dispozitivul.", client.answer("Scrie la ana@example.com sau +40 712 123 456"));
            assertEquals("test-key", apiKey.get());
            assertFalse(requestBody.get().contains("ana@example.com"));
            assertFalse(requestBody.get().contains("712 123 456"));
            assertTrue(requestBody.get().contains("systemInstruction"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void missingKeyFailsWithoutNetworkCall() {
        var client = new GeminiClient(new JsonMapper(), "", "gemini-test", "http://127.0.0.1:1/v1beta");
        assertThrows(IllegalStateException.class, () -> client.answer("Întrebare necunoscută"));
    }

    @Test
    void acceptsResponseAfterPreviousTwelveSecondDeadline() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-test:generateContent", exchange -> {
            LockSupport.parkNanos(Duration.ofSeconds(13).toNanos());
            byte[] answer = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Răspuns întârziat\"}]}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            var client = new GeminiClient(new JsonMapper(), "test-key", "gemini-test",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");
            assertEquals("Răspuns întârziat", client.answer("De ce variază consumul?"));
        } finally {
            server.stop(0);
        }
    }
}
