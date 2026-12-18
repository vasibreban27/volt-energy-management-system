package ro.utcn.ds.authservice.security;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * The RSA key pair that signs application JWTs (RS256).
 *
 * <p>Only auth-service holds the private key. The other services verify tokens with the public key,
 * which auth-service publishes as a JSON Web Key Set at {@code /.well-known/jwks.json}. A service
 * that only verifies tokens can therefore no longer mint them.
 */
public final class JwtKeys {
    private final RSAPrivateCrtKey privateKey;
    private final RSAPublicKey publicKey;
    private final String keyId;

    private JwtKeys(RSAPrivateCrtKey privateKey) {
        try {
            this.privateKey = privateKey;
            this.publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            this.keyId = thumbprint(publicKey);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not derive the JWT public key", exception);
        }
    }

    /**
     * @param base64Pkcs8 a Base64-encoded PKCS#8 (DER) RSA private key of at least 2048 bits
     */
    public static JwtKeys fromBase64(String base64Pkcs8) {
        try {
            byte[] der = Base64.getMimeDecoder().decode(base64Pkcs8.strip());
            var key = (RSAPrivateCrtKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            if (key.getModulus().bitLength() < 2048) {
                throw new IllegalArgumentException("JWT_PRIVATE_KEY must be an RSA key of at least 2048 bits");
            }
            return new JwtKeys(key);
        } catch (IllegalArgumentException invalid) {
            throw invalid;
        } catch (Exception exception) {
            throw new IllegalArgumentException("JWT_PRIVATE_KEY must be a Base64-encoded PKCS#8 RSA private key", exception);
        }
    }

    /** Generates a key that lives only as long as this process (sessions end on restart). */
    public static JwtKeys ephemeral() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return new JwtKeys((RSAPrivateCrtKey) generator.generateKeyPair().getPrivate());
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate a JWT signing key", exception);
        }
    }

    public RSAPrivateCrtKey privateKey() { return privateKey; }

    public RSAPublicKey publicKey() { return publicKey; }

    public String keyId() { return keyId; }

    /** The public key as a JSON Web Key Set (RFC 7517). */
    public Map<String, Object> jwks() {
        return Map.of("keys", List.of(Map.of(
                "kty", "RSA", "use", "sig", "alg", "RS256", "kid", keyId,
                "n", base64Url(publicKey.getModulus()), "e", base64Url(publicKey.getPublicExponent()))));
    }

    /** RFC 7638 thumbprint, used as the key id so a new key gets a new id. */
    private static String thumbprint(RSAPublicKey key) throws Exception {
        String json = "{\"e\":\"" + base64Url(key.getPublicExponent()) + "\",\"kty\":\"RSA\",\"n\":\""
                + base64Url(key.getModulus()) + "\"}";
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String base64Url(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) bytes = java.util.Arrays.copyOfRange(bytes, 1, bytes.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
