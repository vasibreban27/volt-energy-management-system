package ro.utcn.ds.authservice.security;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.service.AuthService;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GatewayAuthorization {

    private static final String ID = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final Set<String> PUBLIC_POSTS = Set.of(
            "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
    private final AuthService authService;

    public void authorize(String method, String forwardedUri, Authentication authentication) {
        String path = requestPath(forwardedUri);
        if (("GET".equals(method) && "/api/auth/csrf".equals(path))
                || ("POST".equals(method) && PUBLIC_POSTS.contains(path))
                || ("OPTIONS".equals(method) && path.startsWith("/api/"))) {
            return;
        }
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().stream().noneMatch(authority ->
                Set.of("ROLE_ADMIN", "ROLE_CLIENT").contains(authority.getAuthority()))) {
            throw new BusinessException(ErrorMessages.UNAUTHORIZED, HttpStatus.UNAUTHORIZED);
        }
        // Resolve the current profile so deleted or demoted accounts lose gateway access.
        AuthUserResponse user = authService.getCurrentUser(UUID.fromString(authentication.getName()));
        // Downstream services trust the role inside the token. When the role changed after the token
        // was issued, reject it so the browser refreshes and receives a token with the current role.
        if (!authentication.getAuthorities().stream()
                .anyMatch(authority -> ("ROLE_" + user.role().name()).equals(authority.getAuthority()))) {
            throw new BusinessException(ErrorMessages.UNAUTHORIZED, HttpStatus.UNAUTHORIZED);
        }
        if (!permits(method, path, user)) {
            throw new BusinessException(ErrorMessages.FORBIDDEN, HttpStatus.FORBIDDEN);
        }
    }

    private boolean permits(String method, String path, AuthUserResponse user) {
        boolean admin = user.role() == Role.ADMIN;
        if (path.equals("/api/auth/me")) return method.equals("GET");
        if (path.equals("/api/auth/logout-all")) return method.equals("POST");
        if (path.equals("/api/auth/admin/users")) return admin && method.equals("POST");
        if (path.equals("/api/auth/admin/user-deletions")) return admin && method.equals("GET");
        if (path.matches("/api/auth/admin/users/" + ID)) return admin && method.equals("DELETE");
        if (path.matches("/api/auth/admin/users/" + ID + "/deletion")) return admin && method.equals("GET");
        if (path.equals("/api/users/me")) return Set.of("GET", "PUT").contains(method);
        if (path.equals("/api/users")) return admin && Set.of("GET", "POST").contains(method);
        if (path.matches("/api/users/" + ID)) {
            if (method.equals("GET")) return admin || path.endsWith("/" + user.id());
            return admin && method.equals("PUT");
        }
        if (path.equals("/api/devices")) return method.equals("GET") || (admin && method.equals("POST"));
        if (path.equals("/api/consumption/daily")) return method.equals("GET");
        if (path.equals("/api/consumption/alerts")) return method.equals("GET");
        // Admin demo: one reading over the threshold, sent through the real ingestion pipeline.
        if (path.matches("/api/consumption/devices/" + ID + "/simulated-overconsumption")) {
            return admin && method.equals("POST");
        }
        if (path.equals("/api/support/messages")) return Set.of("GET", "POST").contains(method);
        if (path.equals("/api/support/conversations")) return method.equals("GET");
        if (path.matches("/api/support/conversations/" + ID + "/messages")) return method.equals("GET");
        if (Set.of("/ws/alerts", "/ws/support", "/ws/chat").contains(path)) return method.equals("GET");
        if (path.matches("/api/devices/" + ID)) {
            return Set.of("GET", "PUT").contains(method) || (admin && method.equals("DELETE"));
        }
        return admin && path.matches("/api/devices/" + ID + "/user")
                && Set.of("PUT", "DELETE").contains(method);
    }

    private String requestPath(String forwardedUri) {
        try {
            URI uri = URI.create(forwardedUri);
            String path = uri.getRawPath();
            if (uri.isAbsolute() || uri.getRawAuthority() != null || uri.getRawFragment() != null
                    || path == null || !(path.startsWith("/api/") || Set.of("/ws/alerts", "/ws/support", "/ws/chat").contains(path)) || path.contains("%")
                    || path.contains("..") || path.contains("//") || path.contains("\\")) {
                throw new IllegalArgumentException();
            }
            return path;
        } catch (IllegalArgumentException exception) {
            throw new BusinessException("Invalid gateway request URI.", HttpStatus.BAD_REQUEST);
        }
    }
}
