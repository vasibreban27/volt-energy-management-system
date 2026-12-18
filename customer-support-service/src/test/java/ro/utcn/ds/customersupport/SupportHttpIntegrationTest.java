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
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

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
class SupportHttpIntegrationTest {
    @Value("${local.server.port}") int port;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper mapper = new JsonMapper();

    @Test
    void authenticatedRulesReturnImmediatelyAndHistoryIsScopedToOwner() throws Exception {
        UUID owner = UUID.randomUUID();
        URI uri = URI.create("http://localhost:" + port + "/api/support/messages");
        HttpResponse<String> denied = http.send(HttpRequest.newBuilder(uri).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(401, denied.statusCode());

        HttpResponse<String> csrfDenied = http.send(HttpRequest.newBuilder(uri)
                .header("Cookie", "access_token=" + token(owner))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"question\":\"Unde văd istoricul?\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, csrfDenied.statusCode());

        var tooShort = http.send(HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token(owner))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"question\":\" a \"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(400, tooShort.statusCode());

        HttpResponse<String> cookieRule = http.send(HttpRequest.newBuilder(uri)
                .header("Cookie", "access_token=" + token(owner) + "; XSRF-TOKEN=csrf-example")
                .header("X-XSRF-TOKEN", "csrf-example")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"question\":\"Cum adaug un dispozitiv?\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, cookieRule.statusCode());

        HttpResponse<String> rule = http.send(HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token(owner))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"question\":\"Unde văd istoricul?\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, rule.statusCode());
        assertEquals("RULE", mapper.readTree(rule.body()).get("source").asText());

        HttpResponse<String> pending = http.send(HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token(owner))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"question\":\"De ce variază tensiunea?\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(202, pending.statusCode());
        assertEquals("PENDING", mapper.readTree(pending.body()).get("status").asText());

        var ownHistory = http.send(HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token(owner)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(3, mapper.readTree(ownHistory.body()).size());
        var strangerHistory = http.send(HttpRequest.newBuilder(uri)
                .header("Authorization", "Bearer " + token(UUID.randomUUID())).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(0, mapper.readTree(strangerHistory.body()).size());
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
