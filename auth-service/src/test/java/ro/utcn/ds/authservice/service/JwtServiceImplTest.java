package ro.utcn.ds.authservice.service;

import org.junit.jupiter.api.Test;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.service.impl.JwtServiceImpl;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceImplTest {

    private final JwtServiceImpl jwt = new JwtServiceImpl(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "auth-service", Duration.ofMinutes(5));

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

    private static UserProfileResponse profile(String firstName, String lastName) {
        return new UserProfileResponse(UUID.randomUUID(), "admin1", firstName, lastName,
                "admin1@example.com", Role.ADMIN, Instant.now(), Instant.now());
    }
}
