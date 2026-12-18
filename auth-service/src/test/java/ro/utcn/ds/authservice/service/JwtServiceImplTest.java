package ro.utcn.ds.authservice.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.security.JwtKeys;
import ro.utcn.ds.authservice.service.impl.JwtServiceImpl;
import ro.utcn.ds.authservice.support.TestJwtKeys;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class JwtServiceImplTest {

    private final JwtServiceImpl jwt = new JwtServiceImpl(TestJwtKeys.KEYS, "auth-service", Duration.ofMinutes(5));

    @Test
    void accessTokenCarriesDisplayNameAndUsername() {
        var claims = jwt.validateAccessToken(jwt.createAccessToken(profile("Alexandru", "Popescu")));

        assertEquals("Alexandru Popescu", claims.get("name", String.class));
        assertEquals("admin1", claims.get("username", String.class));
        assertEquals("ADMIN", claims.get("role", String.class));
    }

    @Test
    void displayNameFallsBackToUsernameWhenNamesAreMissing() {
        var claims = jwt.validateAccessToken(jwt.createAccessToken(profile(null, " ")));

        assertEquals("admin1", claims.get("name", String.class));
    }

    @Test
    void tokensAreSignedWithRs256AndCarryTheKeyId() {
        String token = jwt.createAccessToken(profile("A", "B"));
        var header = Jwts.parser().verifyWith(TestJwtKeys.KEYS.publicKey()).build().parseSignedClaims(token).getHeader();
        assertEquals("RS256", header.getAlgorithm());
        assertEquals(TestJwtKeys.KEYS.keyId(), header.getKeyId());
    }

    @Test
    void rejectsTokensFromAnotherKeyAnHmacSecretOrAnotherIssuer() {
        String foreign = new JwtServiceImpl(JwtKeys.ephemeral(), "auth-service", Duration.ofMinutes(5))
                .createAccessToken(profile("A", "B"));
        assertThrows(JwtException.class, () -> jwt.validateAccessToken(foreign));

        // A service that used to know the shared HS256 secret can no longer mint tokens.
        String hmac = Jwts.builder().issuer("auth-service").subject(UUID.randomUUID().toString())
                .claim("role", "ADMIN").claim("token_type", "access")
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(new byte[32]), Jwts.SIG.HS256).compact();
        assertThrows(RuntimeException.class, () -> jwt.validateAccessToken(hmac));

        String otherIssuer = new JwtServiceImpl(TestJwtKeys.KEYS, "someone-else", Duration.ofMinutes(5))
                .createAccessToken(profile("A", "B"));
        assertThrows(JwtException.class, () -> jwt.validateAccessToken(otherIssuer));
    }

    @Test
    void rejectsExpiredAndServiceTokensAsAccessTokens() throws Exception {
        String expired = new JwtServiceImpl(TestJwtKeys.KEYS, "auth-service", Duration.ofMillis(1))
                .createAccessToken(profile("A", "B"));
        Thread.sleep(5);
        assertThrows(JwtException.class, () -> jwt.validateAccessToken(expired));
        assertThrows(JwtException.class, () -> jwt.validateAccessToken(jwt.createServiceToken("user-service")));
    }

    @Test
    void serviceTokensNameTheirAudience() {
        var claims = Jwts.parser().verifyWith(TestJwtKeys.KEYS.publicKey()).build()
                .parseSignedClaims(jwt.createServiceToken("device-service")).getPayload();
        assertThat(claims.getAudience()).containsExactly("device-service");
        assertEquals("SERVICE", claims.get("role", String.class));
    }

    @Test
    void publishesThePublicKeyAsAJwks() {
        @SuppressWarnings("unchecked")
        var key = ((List<Map<String, Object>>) TestJwtKeys.KEYS.jwks().get("keys")).getFirst();
        assertEquals("RSA", key.get("kty"));
        assertEquals("RS256", key.get("alg"));
        assertEquals(TestJwtKeys.KEYS.keyId(), key.get("kid"));
        assertThat(key).doesNotContainKeys("d", "p", "q");
    }

    private static UserProfileResponse profile(String firstName, String lastName) {
        return new UserProfileResponse(UUID.randomUUID(), "admin1", firstName, lastName,
                "admin1@example.com", Role.ADMIN, Instant.now(), Instant.now());
    }
}
