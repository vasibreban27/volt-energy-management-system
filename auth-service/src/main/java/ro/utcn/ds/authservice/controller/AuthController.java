package ro.utcn.ds.authservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.authservice.api.AuthApi;
import ro.utcn.ds.authservice.dto.request.LoginRequest;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.response.AuthResponse;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.service.AuthService;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AuthController implements AuthApi {

    private final AuthService authService;

    @Value("${app.cookies.secure}")
    private boolean secure;

    @Value("${app.jwt.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    @Override
    public ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token);
    }

    @Override
    public ResponseEntity<AuthUserResponse> register(RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Override
    public ResponseEntity<AuthResponse> login(LoginRequest request) {
        return sessionResponse(authService.login(request));
    }

    @Override
    public ResponseEntity<AuthResponse> refresh(String refreshToken) {
        return sessionResponse(authService.refresh(refreshToken));
    }

    @Override
    public ResponseEntity<Void> logout(String refreshToken) {
        authService.logout(refreshToken);
        return clearedSession();
    }

    @Override
    public ResponseEntity<Void> logoutAll(Authentication authentication) {
        authService.logoutAll(UUID.fromString(authentication.getName()));
        return clearedSession();
    }

    @Override
    public ResponseEntity<AuthUserResponse> me(Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.getCurrentUser(UUID.fromString(authentication.getName())));
    }

    private ResponseEntity<AuthResponse> sessionResponse(AuthService.Session session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE,
                        cookie("access_token", session.accessToken(), "/", session.expiresIn()),
                        cookie("refresh_token", session.refreshToken(), "/api/auth", refreshTokenTtl.toSeconds()))
                .body(new AuthResponse(session.user(), session.expiresIn()));
    }

    private ResponseEntity<Void> clearedSession() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, cookie("access_token", "", "/", 0),
                        cookie("refresh_token", "", "/api/auth", 0))
                .build();
    }

    private String cookie(String name, String value, String path, long maxAge) {
        return ResponseCookie.from(name, value).httpOnly(true).secure(secure)
                .sameSite("Lax").path(path).maxAge(maxAge).build().toString();
    }
}
