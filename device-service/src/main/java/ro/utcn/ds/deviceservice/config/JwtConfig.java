package ro.utcn.ds.deviceservice.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    private final DefaultBearerTokenResolver headerTokenResolver = new DefaultBearerTokenResolver();

    @Bean
    public JwtDecoder jwtDecoder(@Value("${app.jwt.jwks-uri:}") String jwksUri,
                          @Value("${app.jwt.public-key:}") String publicKey,
                          @Value("${app.jwt.issuer}") String issuer,
                          @Value("${spring.application.name}") String serviceName) {
        NimbusJwtDecoder decoder = RsaJwtDecoders.create(jwksUri, publicKey);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), jwt -> validateApplicationClaims(jwt, serviceName)));
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> List.of(
                new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))));
        return converter;
    }

    @Bean
    public BearerTokenResolver bearerTokenResolver() {
        return this::resolveToken;
    }

    private OAuth2TokenValidatorResult validateApplicationClaims(Jwt jwt, String serviceName) {
        String role = jwt.getClaimAsString("role");
        String type = jwt.getClaimAsString("token_type");
        boolean valid = jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(Instant.now());
        if ("service".equals(type)) {
            // A service token is only valid for the service named in its audience.
            valid &= "SERVICE".equals(role) && "auth-service".equals(jwt.getSubject())
                    && jwt.getAudience() != null && jwt.getAudience().contains(serviceName);
        } else {
            valid &= "access".equals(type) && ("ADMIN".equals(role) || "CLIENT".equals(role))
                    && isUserSubject(jwt.getSubject());
        }
        return valid ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Invalid application token.", null));
    }

    private boolean isUserSubject(String subject) {
        try {
            UUID.fromString(subject);
            return true;
        } catch (IllegalArgumentException | NullPointerException exception) {
            return false;
        }
    }

    private String resolveToken(HttpServletRequest request) {
        if (request.getHeader("Authorization") != null) {
            // Never fall back to ambient cookies when an explicit header is supplied.
            return headerTokenResolver.resolve(request);
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("access_token".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
