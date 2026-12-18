package ro.utcn.ds.authservice.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;

/** Local-only OIDC and profile HTTP fixtures; production has no test identity endpoints. */
public class OAuthTestServer implements AutoCloseable {

    /** Starts the loopback provider for a manual smoke run of the actual services. */
    public static void main(String[] args) {
        OAuthTestServer fixture = new OAuthTestServer();
        Runtime.getRuntime().addShutdownHook(new Thread(fixture::close));
        System.out.println(fixture.baseUrl());
    }

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpServer server;
    private final RSAKey signingKey;
    private final RSAKey otherKey;
    private final Map<String, Map<String, Object>> codes = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Object>> profiles = new ConcurrentHashMap<>();
    private volatile boolean usersUnavailable;

    public OAuthTestServer() {
        try {
            signingKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
            otherKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", this::handle);
            server.start();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        codes.clear();
        profiles.clear();
        usersUnavailable = false;
    }

    public int profileCount() {
        return profiles.size();
    }

    @SuppressWarnings("unchecked")
    public void seedProfile(UserProfileResponse profile) {
        profiles.put(profile.id(), mapper.convertValue(profile, Map.class));
    }

    public void usersUnavailable() {
        usersUnavailable = true;
    }

    public void addCode(String code, String nonce, Map<String, Object> overrides) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", baseUrl());
        claims.put("sub", "google-subject-123");
        claims.put("aud", "test-google-client");
        claims.put("iat", Instant.now().getEpochSecond());
        claims.put("exp", Instant.now().plusSeconds(300).getEpochSecond());
        claims.put("nonce", nonce);
        claims.put("email", "google-user@example.com");
        claims.put("email_verified", true);
        claims.put("given_name", "Google");
        claims.put("family_name", "User");
        claims.putAll(overrides);
        codes.put(code, claims);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            switch (path) {
                case "/authorize" -> {
                    Map<String, String> params = query(exchange.getRequestURI().getRawQuery());
                    String code = UUID.randomUUID().toString();
                    addCode(code, params.get("nonce"), Map.of());
                    exchange.getResponseHeaders().set("Location", params.get("redirect_uri") + "?code=" + code
                            + "&state=" + URLEncoder.encode(params.get("state"), StandardCharsets.UTF_8));
                    exchange.sendResponseHeaders(302, -1);
                }
                case "/.well-known/openid-configuration" -> send(exchange, 200, Map.of(
                        "issuer", baseUrl(), "authorization_endpoint", baseUrl() + "/authorize",
                        "token_endpoint", baseUrl() + "/token", "jwks_uri", baseUrl() + "/jwks",
                        "userinfo_endpoint", baseUrl() + "/userinfo", "response_types_supported", new String[]{"code"},
                        "subject_types_supported", new String[]{"public"},
                        "id_token_signing_alg_values_supported", new String[]{"RS256"}));
                case "/jwks" -> send(exchange, 200, Map.of("keys", new Object[]{signingKey.toPublicJWK().toJSONObject()}));
                case "/token" -> token(exchange);
                case "/userinfo" -> {
                    String access = exchange.getRequestHeaders().getFirst("Authorization").substring(7);
                    Map<String, Object> claims = new LinkedHashMap<>(codes.get(access));
                    claims.remove("nonce");
                    claims.remove("bad_signature");
                    send(exchange, 200, claims);
                }
                default -> users(exchange, path);
            }
        } catch (Exception exception) {
            send(exchange, 500, Map.of("error", exception.getClass().getSimpleName()));
        } finally {
            exchange.close();
        }
    }

    private void token(HttpExchange exchange) throws Exception {
        Map<String, String> form = query(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String code = form.get("code");
        Map<String, Object> claims = new LinkedHashMap<>(codes.get(code));
        boolean badSignature = Boolean.TRUE.equals(claims.remove("bad_signature"));
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test-key").build(),
                JWTClaimsSet.parse(claims));
        jwt.sign(new RSASSASigner(badSignature ? otherKey : signingKey));
        send(exchange, 200, Map.of("access_token", code, "token_type", "Bearer", "expires_in", 300,
                "scope", "openid email profile", "id_token", jwt.serialize()));
    }

    @SuppressWarnings("unchecked")
    private void users(HttpExchange exchange, String path) throws IOException {
        if (!path.startsWith("/api/users")) {
            send(exchange, 404, Map.of());
            return;
        }
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        if (authorization == null) {
            send(exchange, 401, Map.of());
            return;
        }
        var key = Keys.hmacShaKeyFor(Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="));
        var claims = Jwts.parser().verifyWith(key).requireIssuer("auth-service")
                .build().parseSignedClaims(authorization.substring(7)).getPayload();
        boolean service = "service".equals(claims.get("token_type"))
                && "SERVICE".equals(claims.get("role")) && "auth-service".equals(claims.getSubject());
        boolean admin = "access".equals(claims.get("token_type")) && "ADMIN".equals(claims.get("role"));
        if (!service && !admin) {
            send(exchange, 403, Map.of());
            return;
        }
        if (usersUnavailable) {
            send(exchange, 503, Map.of());
            return;
        }
        Map<String, String> params = query(exchange.getRequestURI().getRawQuery());
        if (path.equals("/api/users/by-email") || path.equals("/api/users/by-username")) {
            String field = path.endsWith("by-email") ? "email" : "username";
            var found = profiles.values().stream()
                    .filter(profile -> profile.get(field).toString().equalsIgnoreCase(params.get(field)))
                    .findFirst();
            send(exchange, found.isPresent() ? 200 : 404, found.orElse(Map.of()));
        } else if (path.equals("/api/users") && exchange.getRequestMethod().equals("POST")) {
            Map<String, Object> profile = mapper.readValue(exchange.getRequestBody(), Map.class);
            if (profile.containsKey("password") || (!admin && !"CLIENT".equals(profile.get("role")))) {
                send(exchange, 400, Map.of());
                return;
            }
            boolean duplicateUsername = profiles.values().stream().anyMatch(existing ->
                    existing.get("username").equals(profile.get("username")));
            boolean duplicateEmail = profiles.values().stream().anyMatch(existing ->
                    existing.get("email").toString().equalsIgnoreCase(profile.get("email").toString()));
            if (duplicateUsername || duplicateEmail) {
                send(exchange, 409, Map.of("status", 409, "message", duplicateUsername
                        ? "Username is already in use." : "Email is already in use."));
                return;
            }
            UUID id = UUID.randomUUID();
            profile.put("id", id.toString());
            profile.put("createdAt", Instant.now().toString());
            profile.put("updatedAt", Instant.now().toString());
            profiles.put(id, profile);
            send(exchange, 201, profile);
        } else {
            UUID id = UUID.fromString(path.substring("/api/users/".length()));
            if (exchange.getRequestMethod().equals("DELETE")) {
                profiles.remove(id);
                exchange.sendResponseHeaders(204, -1);
            } else {
                send(exchange, profiles.containsKey(id) ? 200 : 404, profiles.getOrDefault(id, Map.of()));
            }
        }
    }

    private Map<String, String> query(String query) {
        Map<String, String> result = new LinkedHashMap<>();
        if (query != null && !query.isEmpty()) {
            for (String pair : query.split("&")) {
                String[] parts = pair.split("=", 2);
                result.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                        parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
            }
        }
        return result;
    }

    private void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
