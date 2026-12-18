package ro.utcn.ds.monitoringservice.config;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
@Configuration(proxyBeanMethods = false)
public class JwtConfig {
    private final DefaultBearerTokenResolver fromHeader = new DefaultBearerTokenResolver();
    @Bean
    JwtDecoder jwtDecoder(@Value("${app.jwt.jwks-uri:}") String jwksUri,
                          @Value("${app.jwt.public-key:}") String publicKey,
                          @Value("${app.jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = RsaJwtDecoders.create(jwksUri, publicKey);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), jwt -> {
                    String role = jwt.getClaimAsString("role");
                    String type = jwt.getClaimAsString("token_type");
                    boolean ok = jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(Instant.now())
                            && "access".equals(type) && ("ADMIN".equals(role) || "CLIENT".equals(role));
                    try { UUID.fromString(jwt.getSubject()); } catch (RuntimeException ex) { ok = false; }
                    return ok ? OAuth2TokenValidatorResult.success() :
                            OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid app token", null));
                }));
        return decoder;
    }
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> List.of(
                new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))));
        return converter;
    }
    @Bean
    BearerTokenResolver bearerTokenResolver() {
        return request -> {
            if (request.getHeader("Authorization") != null) return fromHeader.resolve(request);
            if (request.getCookies() != null) for (Cookie cookie : request.getCookies())
                if ("access_token".equals(cookie.getName())) return cookie.getValue();
            return null;
        };
    }
}
