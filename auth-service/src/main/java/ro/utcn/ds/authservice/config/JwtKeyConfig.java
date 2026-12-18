package ro.utcn.ds.authservice.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ro.utcn.ds.authservice.security.JwtKeys;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class JwtKeyConfig {

    /**
     * Loads JWT_PRIVATE_KEY. Without it, local development uses a key generated at startup: other
     * services fetch the public key from the JWKS endpoint, so nothing else needs configuring, but
     * every restart ends existing sessions. Production sets app.jwt.require-private-key=true.
     */
    @Bean
    JwtKeys jwtKeys(@Value("${app.jwt.private-key:}") String privateKey,
                    @Value("${app.jwt.require-private-key:false}") boolean required) {
        if (!privateKey.isBlank()) return JwtKeys.fromBase64(privateKey);
        if (required) {
            throw new IllegalStateException("JWT_PRIVATE_KEY is required: a Base64-encoded PKCS#8 RSA private key");
        }
        log.warn("JWT_PRIVATE_KEY is not set; using a temporary signing key. Sessions end when auth-service restarts.");
        return JwtKeys.ephemeral();
    }
}
