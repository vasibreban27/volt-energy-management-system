package ro.utcn.ds.monitoringservice.config;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Builds the RS256 decoder for tokens issued by auth-service.
 *
 * <p>Normally the public key comes from auth-service's JWKS endpoint (JWT_JWKS_URI); Nimbus caches it
 * and fetches it again when a token names an unknown key id, so a new auth-service key is picked up
 * without a restart. JWT_PUBLIC_KEY (Base64 X.509) pins one key instead, which tests use.
 * Only auth-service holds the private key, so this service cannot create tokens.
 */
final class RsaJwtDecoders {
    private RsaJwtDecoders() {
    }

    static NimbusJwtDecoder create(String jwksUri, String publicKey) {
        if (publicKey != null && !publicKey.isBlank()) {
            try {
                byte[] der = Base64.getMimeDecoder().decode(publicKey.strip());
                var key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
                return NimbusJwtDecoder.withPublicKey(key).signatureAlgorithm(SignatureAlgorithm.RS256).build();
            } catch (Exception exception) {
                throw new IllegalArgumentException("JWT_PUBLIC_KEY must be a Base64-encoded X.509 RSA public key", exception);
            }
        }
        if (jwksUri == null || jwksUri.isBlank()) {
            throw new IllegalStateException("Set JWT_JWKS_URI to auth-service's /.well-known/jwks.json");
        }
        return NimbusJwtDecoder.withJwkSetUri(jwksUri).jwsAlgorithm(SignatureAlgorithm.RS256).build();
    }
}
