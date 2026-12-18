package ro.utcn.ds.monitoringservice.support;

import com.nimbusds.jose.crypto.RSASSASigner;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/** A key pair for tests only; the services are configured with its public half in tests. */
public final class TestJwtKeys {
    public static final String PUBLIC_KEY = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA0+cyet5Uv4F94CZ9SrDzR2WA8q8yUbv+a0H7o1ym4F7k4u+GFRhi54WcdbFGw9ibIPC5jU6H+0YKYr4sYYwbsduMGAIJewN+a9TsMvHNb7mTaXnPDXxOfuBZ/VloGYJErHq4upbk1Za3wll451HtITA7T6drK5CB63QnOBLCoKIn6pWP8fr4j4kupSAWd1lxK4jKX/Bm9/kEXU2LzthPNK573gupegQjrDfb0RLsFXTXwkbktanwrZMRNvV48LTAhT5bGjd3ARi3ff0fVEl/WB8qkJUg12/nEKhxfHshSdK+M2C6cvZnu51LKrNlbn7z4Dw2rtgp4mCdD4dREF2pYwIDAQAB";
    private static final String PRIVATE_KEY = "MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDT5zJ63lS/gX3gJn1KsPNHZYDyrzJRu/5rQfujXKbgXuTi74YVGGLnhZx1sUbD2Jsg8LmNTof7RgpivixhjBux24wYAgl7A35r1Owy8c1vuZNpec8NfE5+4Fn9WWgZgkSseri6luTVlrfCWXjnUe0hMDtPp2srkIHrdCc4EsKgoifqlY/x+viPiS6lIBZ3WXEriMpf8Gb3+QRdTYvO2E80rnveC6l6BCOsN9vREuwVdNfCRuS1qfCtkxE29XjwtMCFPlsaN3cBGLd9/R9USX9YHyqQlSDXb+cQqHF8eyFJ0r4zYLpy9me7nUsqs2VufvPgPDau2CniYJ0Ph1EQXaljAgMBAAECggEAN6zAC55MwABC1VjnhG9XjAO0TI8Rdn4hS4cLmZFnWv4zvxhVr0c3/UKSqC2KvTw1DgORjPn8Kl3trqHuwTZxtFpNxaULXqG9XpGT+ZKkel1UyNqzNwTZDubdXf5WppUee/7GeGfa+e9empateIGC/zxP6Q7AzrJqIDXldAshzdgyh3Uy2/bnkho7vUcqXioEoeQ5+cE9CUhIgNTBnLjpFcW147yOZwb0l04tlN6v8rVW5lv3sY9FExYYcvhvZZsI8B2iTUYmiyhzeWUsxeoUkGlOikOXbA02kpTintBSEchCvcHj+A1VLDZEFe4SHGeegi+cjYw6iAZ0ppyroTHf8QKBgQDzjjjtIFI65dIwLf9AuAbOX4Ohm7bRAmWhkOJjsb/47Fp8YWkf8hVxgJ2w0bLJ+1Q931PYk9ujyAzrBNAy+VETj2Ut5NNWGvQCbazisdR6Oz3Z46pFhEOr6JiBtURkcMk+Fc+bO+/0i+6c/As9kv0OAyCNy4tVcG2Dda4iGzRkiQKBgQDeuvOfooxWHLOP3/GyLgx3HkDWq2iClFa+00xcJF9NMD8CqWxnQNEZ0j0C2uq6lw2P2wbwZY6CnyeSAzYVL6fZVkTmGYIai8t+fPgG1Bnn82MuhExJbCuNgm8KLA9Aezg0qeefuo07yFkdW2PmOeOXmurD2tQ5pJ4X9u2A4OO7iwKBgQCItE5tgpPFLVQh6N95wxFG6sOmhRFDFZZX7kuz64Q2QuuzHrXz0VyJ3cglBD7XMjOhmuWkDbHdpx7hF02JHvmMAhOng+W/UdeeOVMt1uTNSs03rJrY9BlLt31KaKUfv1Klf3aMykKwP47KHIpuoD9bixPNou7tIPLHM9lumVh6CQKBgDtZR4d28bwUY8hnnOikmo+3EQHipLN+wWqRtRwsWPShcXjNGmSdAdrGiZlUKg3UKDn32+58sS+fJxUiI+wbSbeA5FUH4QIf0/Z9aD2xkMGcugXwHL/HwgcwBVSJjvrYmo5145FNTUrrxMssyf7T2BBSqFHN4pUFh1bNZlXcFvKnAoGBAI3b+xPo7wxjjE0bBOqHZPBbdVXSTsnY5629Ij1+RT9CgTJ7191Dko9tYWhF7tGspO8B6KUX/dEo2ZpZDuVL/817RzLyMFRIWJfd8GAKm3y9nQy+IoFS8eZgZ6VbeeA2Ti3XyUW2tPQZjiqQITYq95yeQXhgeGTMX2sGVz4R0Xf6";

    private TestJwtKeys() {
    }

    public static RSASSASigner signer() {
        try {
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(PRIVATE_KEY)));
            return new RSASSASigner(key);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
