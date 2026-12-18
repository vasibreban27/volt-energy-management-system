package ro.utcn.ds.authservice.service.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.security.JwtKeys;
import ro.utcn.ds.authservice.service.JwtService;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtServiceImpl implements JwtService {

    private final JwtKeys keys;
    private final JwtParser parser;
    private final String issuer;
    private final Duration accessTokenTtl;

    public JwtServiceImpl(
            JwtKeys keys,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.access-token-ttl}") Duration accessTokenTtl
    ) {
        this.keys = keys;
        this.issuer = issuer;
        if (accessTokenTtl.isNegative() || accessTokenTtl.isZero()) {
            throw new IllegalArgumentException("Access-token lifetime must be positive.");
        }
        this.accessTokenTtl = accessTokenTtl;
        this.parser = Jwts.parser().verifyWith(keys.publicKey()).requireIssuer(issuer)
                .require("token_type", "access").build();
    }

    @Override
    public String createAccessToken(UserProfileResponse profile) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(keys.keyId()).and()
                .issuer(issuer)
                .subject(profile.id().toString())
                .claim("email", profile.email())
                .claim("username", profile.username())
                .claim("name", displayName(profile))
                .claim("role", profile.role().name())
                .claim("token_type", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenTtl)))
                .signWith(keys.privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    private static String displayName(UserProfileResponse profile) {
        String name = ((profile.firstName() == null ? "" : profile.firstName()) + " "
                + (profile.lastName() == null ? "" : profile.lastName())).strip();
        return name.isEmpty() ? profile.username() : name;
    }

    @Override
    public String createServiceToken(String audience) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(keys.keyId()).and()
                .issuer(issuer)
                .subject("auth-service")
                .audience().add(audience).and()
                .claim("role", "SERVICE")
                .claim("token_type", "service")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(keys.privateKey(), Jwts.SIG.RS256)
                .compact();
    }

    @Override
    public Claims validateAccessToken(String token) {
        var signed = parser.parseSignedClaims(token);
        if (!"RS256".equals(signed.getHeader().getAlgorithm())
                || signed.getPayload().getExpiration() == null) {
            throw new IllegalArgumentException("Invalid access token.");
        }
        Claims claims = signed.getPayload();
        UUID.fromString(claims.getSubject());
        Role.valueOf(claims.get("role", String.class));
        return claims;
    }

    @Override
    public long getAccessTokenExpiresIn() {
        return accessTokenTtl.toSeconds();
    }
}
