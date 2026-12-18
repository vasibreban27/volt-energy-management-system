package ro.utcn.ds.customersupport.config;

import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, BearerTokenResolver resolver,
                                            JwtAuthenticationConverter converter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .addFilterBefore(new CookieCsrfGuardFilter(), BearerTokenAuthenticationFilter.class)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.bearerTokenResolver(resolver)
                        .jwt(j -> j.jwtAuthenticationConverter(converter)));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${app.jwt.jwks-uri:}") String jwksUri,
                          @Value("${app.jwt.public-key:}") String publicKey,
                          @Value("${app.jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = RsaJwtDecoders.create(jwksUri, publicKey);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), jwt -> {
                    String role = jwt.getClaimAsString("role");
                    boolean ok = jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(Instant.now())
                            && "access".equals(jwt.getClaimAsString("token_type"))
                            && ("ADMIN".equals(role) || "CLIENT".equals(role));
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
        DefaultBearerTokenResolver fromHeader = new DefaultBearerTokenResolver();
        return request -> {
            if (request.getHeader("Authorization") != null) return fromHeader.resolve(request);
            if (request.getCookies() != null) for (Cookie cookie : request.getCookies())
                if ("access_token".equals(cookie.getName())) return cookie.getValue();
            return null;
        };
    }
}
